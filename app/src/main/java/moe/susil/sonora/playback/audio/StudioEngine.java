package moe.susil.sonora.playback.audio;

/** Single audio-thread owner per sink. Plans contain no mutable playback state. */
public final class StudioEngine {
    public static final int GAIN=1, WIDTH=2, PAN=3, MIX=4, DRIVE=5, LOW=6, HIGH=7,
            DELAY=8, COMPRESS=9, FORMULA=10, PHASER=11, ROOM=12, BASS=13;
    public static final int SINE=1, TRIANGLE=2, LEVEL=3, BEAT=4, LEAVING=5, ARRIVING=6;
    public static final class Param {
        final float from, span, rate, phase;
        final int mover;
        public Param(float from, float to, int mover, float rate, float phase) {
            this.from=from; span=to-from; this.mover=mover; this.rate=rate; this.phase=phase;
        }
        float read(double seconds, float level, float beat, float blend) {
            if (mover==0) return from;
            float v;
            switch (mover) {
                case LEVEL: v=level; break;
                case BEAT: v=beat; break;
                case LEAVING: v=Math.max(0,blend); break;
                case ARRIVING: v=Math.max(0,-blend); break;
                default:
                    double x=seconds*rate+phase;
                    v=mover==SINE ? (float)(0.5-0.5*Math.cos(x*6.283185307))
                            : (float)(1-Math.abs(2*(x-Math.floor(x))-1));
            }
            return from+span*v;
        }
    }
    public static final class Node {
        final int op, input, other;
        final Param a,b,mix;
        final String expression;
        public Node(int op,int input,int other,Param a,Param b,Param mix,String expression) {
            this.op=op; this.input=input; this.other=other;
            this.a=a; this.b=b; this.mix=mix; this.expression=expression;
        }
    }
    public static final class Plan {
        final Node[] nodes;
        final String graphKey;
        final boolean needsDelay;
        public Plan(Node[] nodes) { this(nodes, null); }
        public Plan(Node[] nodes, String graphKey) {
            if (nodes.length<1 || nodes.length>12) throw new IllegalArgumentException();
            this.nodes=nodes.clone();
            this.graphKey=graphKey;
            boolean delay=false;
            for(Node n:this.nodes) delay|=n.op==DELAY || n.op==ROOM;
            needsDelay=delay;
        }

        // Only controls of the very same validated manifest may change in place.
        boolean sameGraph(Plan other) {
            return other!=null && graphKey!=null && graphKey.equals(other.graphKey);
        }
    }

    // 512 ms at 96 kHz. One delay/room per graph, logical clear on seek.
    private volatile float[] ring;
    /** Called by the control thread before publishing a delay plan or attaching a deck. */
    public synchronized void preparePlan(Plan plan) {
        if(plan!=null && plan.needsDelay && ring==null) ring=new float[98304];
    }
    private final float[] left=new float[13], right=new float[13];
    private final float[] z=new float[26], history=new float[26];
    private final float[] a=new float[12], b=new float[12], mix=new float[12];
    private final float[] targetA=new float[12], targetB=new float[12], targetMix=new float[12];
    private int rate, channels, cursor, valid, frames, overruns, countdown;
    private float wet, level, beat, peak, smooth;
    private float dryEnergy, wetEnergy, matchGain=1f, levelMatchTarget=1f;
    private float energyCoef, matchCoef;
    private boolean clearTail;
    private double seconds;
    private Plan current, tripped;
    private long started;

    public void configure(int sampleRate,int channelCount) {
        rate=sampleRate; channels=channelCount;
        smooth=rate>0 ? 1f/(0.008f*rate) : 1;
        energyCoef=rate>0 ? 1f/(0.6f*rate) : 1;
        matchCoef=rate>0 ? 1f/(0.12f*rate) : 1;
        reset();
    }
    public void reset() {
        current=null; tripped=null; wet=0; overruns=frames=0; started=0;
        dryEnergy=wetEnergy=0; matchGain=levelMatchTarget=1; clearTail=false;
    }
    private void begin(Plan plan) {
        current=plan;
        java.util.Arrays.fill(z,0);
        java.util.Arrays.fill(history,0);
        valid=cursor=countdown=0; seconds=0; level=beat=peak=0;
        dryEnergy=wetEnergy=0; matchGain=levelMatchTarget=1;
    }
    /** Only discard non-finite data. The downstream linked limiter owns peak control. */
    private static float finite(float x) {
        return Float.isFinite(x) ? x : 0;
    }
    private static float unit(float x) {
        return Math.max(0f,Math.min(1f,finite(x)));
    }

    public boolean supportsFormat() { return channels==2 && rate>=16000 && rate<=96000; }

    /** Gapless playback keeps modulation continuous but never recirculates the previous song. */
    public void onStreamBoundary() { clearTail=true; }
    private static float formula(String program,float in,float other,float a,float b) {
        // Finite instruction set, selected once at import. No script runtime.
        switch (program) {
            case "in*a": return in*a;
            case "in*a+other*b": return in*a+other*b;
            case "tanh(in*a)": return (float)Math.tanh(in*a);
            case "abs(in)": return Math.abs(in);
            default: return in;
        }
    }
    private void targets(Node[] nodes,float blend) {
        float dt=32f/rate;
        peak=unit(peak);
        if (peak>0.12f && peak>level*1.8f && beat<0.55f) beat=1;
        beat*=1-dt*5;
        level+=(peak-level)*dt*(peak>level?100:5);
        peak=0;
        for(int i=0;i<nodes.length;i++) {
            Node n=nodes[i];
            float x=n.a.read(seconds,level,beat,blend);
            float y=n.b.read(seconds,level,beat,blend);
            if(n.op==LOW || n.op==HIGH || n.op==BASS || n.op==PHASER)
                x=(float)(1-Math.exp(-6.283185307*x/rate));
            if(n.op==DRIVE || n.op==COMPRESS) x=(float)Math.pow(10,x/20);
            if(n.op==DELAY || n.op==ROOM) x=Math.max(1,x*rate/1000);
            targetA[i]=x; targetB[i]=y; targetMix[i]=n.mix.read(seconds,level,beat,blend);
            if(seconds==0) { a[i]=x; b[i]=y; mix[i]=targetMix[i]; }
        }
    }
    public boolean process(float[] pcm,int count,Plan requested,float amount,boolean exact,float blend) {
        return process(pcm,count,requested,amount,exact,blend,false,false);
    }

    /**
     * Comparison keeps the selected graph warm, while returning untouched dry PCM once
     * its wet ramp lands at zero. Both decks get a smaller budget during an overlap.
     */
    public boolean process(float[] pcm,int count,Plan requested,float amount,boolean exact,float blend,
                           boolean comparing,boolean matchLevel) {
        if(exact || !supportsFormat()) {
            if(current!=null || tripped!=null || clearTail) reset();
            return false;
        }
        // A new graph is published only after every registered engine is prepared.
        // A defensive bypass here avoids allocating on the rendering thread.
        float[] delayRing=ring;
        if(requested!=null && requested.needsDelay && delayRing==null) requested=null;
        if(requested!=tripped && tripped!=null) {
            tripped=null; overruns=frames=0; started=0;
        }
        if(tripped!=null && requested==tripped) requested=null;
        if(current==null && requested==null) return false;
        if(current!=null && current!=requested && current.sameGraph(requested)) {
            // Preserve history and parameter smoothing; refresh coefficient targets at the next frame.
            current=requested; countdown=0;
        }
        if(clearTail) {
            // No memset/allocate: the validity window excludes all old delay samples.
            valid=cursor=0; clearTail=false;
            dryEnergy=wetEnergy=0; matchGain=levelMatchTarget=1;
        }
        long start=System.nanoTime();
        float intensity=unit(amount);
        boolean touched=false;
        int workFrames=0;
        for(int p=0;p+1<count;p+=2) {
            if(current!=requested && wet<=0) {
                if(requested==null) { current=null; break; }
                begin(requested);
            }
            workFrames++;
            float goal=current==requested && !comparing ? intensity : 0;
            wet+=Math.max(-smooth,Math.min(smooth,goal-wet));
            Node[] nodes=current.nodes;
            if(countdown--==0) { targets(nodes,blend); countdown=31; }
            left[0]=finite(pcm[p]); right[0]=finite(pcm[p+1]);
            peak=Math.max(peak,Math.max(Math.abs(left[0]),Math.abs(right[0])));
            for(int i=0;i<nodes.length;i++) {
                Node n=nodes[i];
                float x=a[i]+=(targetA[i]-a[i])*smooth;
                float y=b[i]+=(targetB[i]-b[i])*smooth;
                float m=mix[i]+=(targetMix[i]-mix[i])*smooth;
                float l=left[n.input], r=right[n.input];
                if(n.op==COMPRESS) {
                    float amplitude=Math.max(Math.abs(l),Math.abs(r));
                    float env=z[i*2];
                    env+=(amplitude-env)*(amplitude>env?100f:6.67f)/rate;
                    z[i*2]=env;
                    x=env>x ? (float)Math.pow(x/env,1-1/y) : 1;
                }
                for(int c=0;c<2;c++) {
                    float dry=c==0?l:r, other=c==0?r:l, v=dry;
                    int j=i*2+c;
                    switch(n.op) {
                        case COMPRESS: case GAIN: v*=x; break;
                        case WIDTH: v=((dry+other)*x+(dry-other)*y)*0.5f; break;
                        case PAN: v*=1-Math.max(0,c==0?x:-x); break;
                        case MIX: v=dry*x+(c==0?left:right)[n.other]*y; break;
                        case DRIVE: v=(float)Math.tanh(dry*x); break;
                        case FORMULA: v=formula(n.expression,dry,other,x,y); break;
                        case LOW: case HIGH: case BASS:
                            z[j]+=(dry-z[j])*x;
                            v=n.op==LOW?z[j]:n.op==HIGH?dry-z[j]:dry+y*z[j]; break;
                        case PHASER:
                            float k=1-x;
                            v=history[j]-k*dry;
                            history[j]=dry+k*v; break;
                        case ROOM: case DELAY:
                            float delay=n.op==ROOM && c==1?x*1.23f:x;
                            int offset=(int)delay;
                            int pos=(cursor-offset*2+delayRing.length)%delayRing.length+c;
                            float first=valid>=offset?delayRing[pos]:0;
                            float second=valid>offset?delayRing[(pos+delayRing.length-2)%delayRing.length]:0;
                            v=first+(second-first)*(delay-offset);
                            delayRing[cursor+c]=finite(dry+v*y);
                            if(c==1) { cursor=(cursor+2)%delayRing.length; valid=Math.min(valid+1,delayRing.length/2); }
                            break;
                    }
                    (c==0?left:right)[i+1]=finite(dry+(v-dry)*m);
                }
            }
            // Match the processed mix to the original RMS approximately, only when requested.
            // Estimate using the intended mix even in A mode; never change settled dry samples.
            float dryL=left[0], dryR=right[0];
            float outL=left[nodes.length], outR=right[nodes.length];
            if(matchLevel || matchGain!=1f) {
                float intended=intensity;
                float ml=dryL+intended*(outL-dryL), mr=dryR+intended*(outR-dryR);
                dryEnergy+=(finite(dryL*dryL+dryR*dryR)-dryEnergy)*energyCoef;
                wetEnergy+=(finite(ml*ml+mr*mr)-wetEnergy)*energyCoef;
                if(countdown==31) {
                    float target=matchLevel && dryEnergy>1e-7f && wetEnergy>1e-7f
                            ? Math.max(0.5f,Math.min(2f,(float)Math.sqrt(dryEnergy/wetEnergy))) : 1f;
                    // Store target in a field to avoid per-sample square roots.
                    levelMatchTarget=target;
                }
                matchGain+=(levelMatchTarget-matchGain)*matchCoef;
                if(!matchLevel && Math.abs(matchGain-1)<0.0001f) matchGain=levelMatchTarget=1;
            }
            if(wet>0) {
                float trim=matchGain==1f ? 1f : 1f+(matchGain-1f)*Math.min(1f,wet/Math.max(0.0001f,intensity));
                pcm[p]=finite((dryL+wet*(outL-dryL))*trim);
                pcm[p+1]=finite((dryR+wet*(outR-dryR))*trim);
                touched=true;
            }
            seconds+=1.0/rate;
        }
        started+=System.nanoTime()-start;
        frames+=workFrames;
        if(frames>=rate/20) {
            if(overBudget(started,frames,blend!=0f)) tripped=current;
            frames=0; started=0;
        }
        return touched;
    }
    boolean overBudget(long nanos,int samples) { return overBudget(nanos,samples,false); }
    boolean overBudget(long nanos,int samples,boolean blending) {
        // When both decks run, divide the Studio allowance between them.
        long allowance=blending ? 175000000L : 350000000L;
        overruns=nanos>allowance*samples/rate ? overruns+1 : 0;
        return overruns>=3;
    }
    public boolean overloaded() { return tripped!=null; }
}
