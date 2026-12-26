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
        public Plan(Node[] nodes) {
            if (nodes.length<1 || nodes.length>12) throw new IllegalArgumentException();
            this.nodes=nodes.clone();
        }
    }

    // 512 ms at 96 kHz. One delay/room per graph, logical clear on seek.
    private final float[] ring=new float[98304];
    private final float[] left=new float[13], right=new float[13];
    private final float[] z=new float[26], history=new float[26];
    private final float[] a=new float[12], b=new float[12], mix=new float[12];
    private final float[] targetA=new float[12], targetB=new float[12], targetMix=new float[12];
    private int rate, channels, cursor, valid, frames, overruns, countdown;
    private float wet, level, beat, peak, smooth;
    private double seconds;
    private Plan current, tripped;
    private long started;

    public void configure(int sampleRate,int channelCount) {
        rate=sampleRate; channels=channelCount;
        smooth=rate>0 ? 1f/(0.008f*rate) : 1;
        reset();
    }
    public void reset() {
        current=null; tripped=null; wet=0; overruns=frames=0; started=0;
    }
    private void begin(Plan plan) {
        current=plan;
        java.util.Arrays.fill(z,0);
        java.util.Arrays.fill(history,0);
        valid=cursor=countdown=0; seconds=0; level=beat=peak=0;
    }
    private static float safe(float x) {
        return Float.isFinite(x) ? Math.max(-1f,Math.min(1f,x)) : 0;
    }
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
        if(exact || channels!=2 || rate<16000 || rate>96000) {
            current=null; wet=0; return false;
        }
        if(requested!=tripped) tripped=null;
        if(requested==tripped) requested=null;
        if(current==null && requested==null) return false;
        long start=System.nanoTime();
        boolean touched=false;
        for(int p=0;p+1<count;p+=2) {
            if(current!=requested && wet<=0) {
                if(requested==null) { current=null; break; }
                begin(requested);
            }
            touched=true;
            float goal=current==requested ? safe(amount) : 0;
            wet+=Math.max(-smooth,Math.min(smooth,goal-wet));
            Node[] nodes=current.nodes;
            if(countdown--==0) { targets(nodes,blend); countdown=31; }
            left[0]=safe(pcm[p]); right[0]=safe(pcm[p+1]);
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
                            int pos=(cursor-offset*2+ring.length)%ring.length+c;
                            float first=valid>=offset?ring[pos]:0;
                            float second=valid>offset?ring[(pos+ring.length-2)%ring.length]:0;
                            v=first+(second-first)*(delay-offset);
                            ring[cursor+c]=safe(dry+v*y);
                            if(c==1) { cursor=(cursor+2)%ring.length; valid=Math.min(valid+1,ring.length/2); }
                            break;
                    }
                    (c==0?left:right)[i+1]=Math.max(-4f,Math.min(4f,dry+(v-dry)*m));
                }
            }
            pcm[p]=safe(left[0]+wet*(left[nodes.length]-left[0]));
            pcm[p+1]=safe(right[0]+wet*(right[nodes.length]-right[0]));
            seconds+=1.0/rate;
        }
        started+=System.nanoTime()-start;
        frames+=count/2;
        if(frames>=rate/20) {
            if(overBudget(started,frames)) tripped=current;
            frames=0; started=0;
        }
        return touched;
    }
    boolean overBudget(long nanos,int samples) {
        overruns=nanos>350000000L*samples/rate ? overruns+1 : 0;
        return overruns>=3;
    }
    public boolean overloaded() { return tripped!=null; }
}
