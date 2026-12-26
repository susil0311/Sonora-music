package moe.susil.sonora.playback.audio;

import org.junit.Test;
import static org.junit.Assert.*;
import static moe.susil.sonora.playback.audio.StudioEngine.*;

public class StudioEngineTest {
    private static Param fixed(float x) { return new Param(x,x,0,0,0); }
    private static Plan graph(int op, Param a, float b) {
        return new Plan(new Node[]{new Node(op,0,0,a,fixed(b),fixed(1),"")});
    }
    private final StudioEngine engine=new StudioEngine();
    private final float[] pcm=new float[2048];
    private void render(Plan plan,float input,float blend) {
        java.util.Arrays.fill(pcm,input);
        engine.process(pcm,pcm.length,plan,1,false,blend);
    }
    @Test public void exactAndUnsupportedBypass() {
        engine.configure(48000,2);
        Plan plan=graph(GAIN,fixed(2),0);
        render(plan,0.2f,0);
        pcm[0]=Float.NaN;
        pcm[1]=-0f;
        float[] original=pcm.clone();
        assertFalse(engine.process(pcm,pcm.length,plan,1,true,0));
        engine.configure(192000,2);
        assertFalse(engine.process(pcm,pcm.length,plan,1,false,0));
        for(int i=0;i<pcm.length;i++) assertEquals(Float.floatToRawIntBits(original[i]),Float.floatToRawIntBits(pcm[i]));
    }
    @Test public void gainClippingAndZeroLatency() {
        engine.configure(48000,2);
        Plan plan=graph(GAIN,fixed(2),0);
        render(plan,0.2f,0);
        assertEquals(0.4f,pcm[2046],0.0001f);
        java.util.Arrays.fill(pcm,0);
        pcm[0]=0.8f; pcm[1]=Float.NaN;
        engine.process(pcm,pcm.length,plan,1,false,0);
        assertEquals(1f,pcm[0],0f);
        assertEquals(0f,pcm[1],0f);
        for(int i=2;i<pcm.length;i++) assertEquals(0f,pcm[i],0f);
    }
    @Test public void transitionDirectionAndRamp() {
        engine.configure(48000,2);
        Plan fade=graph(GAIN,new Param(1,0,LEAVING,0,0),0);
        render(fade,0.5f,-1);
        assertEquals(0.5f,pcm[2046],0.0001f);
        render(fade,0.5f,1);
        assertTrue(pcm[0]>0.49f && pcm[2046]<0.05f);
        render(null,0.5f,0);
        assertEquals(0.5f,pcm[2046],0.0001f);
    }
    @Test public void delaySeekAndMemoryCeiling() throws Exception {
        engine.configure(96000,2);
        Plan plan=graph(DELAY,fixed(500),0.85f);
        render(plan,0.3f,0);
        engine.reset();
        for(int n=0;n<52;n++) {
            render(plan,0,0);
            for(float x:pcm) assertEquals(0f,x,0f);
        }
        int bytes=0;
        for(java.lang.reflect.Field f:StudioEngine.class.getDeclaredFields()) {
            if(f.getType()!=float[].class) continue;
            f.setAccessible(true);
            bytes+=4*((float[])f.get(engine)).length;
        }
        assertTrue(bytes<400000);
    }
    @Test public void repeatedOverrunsOnly() {
        engine.configure(48000,2);
        assertFalse(engine.overBudget(20000000,2400));
        assertFalse(engine.overBudget(1000,2400));
        assertFalse(engine.overBudget(20000000,2400));
        assertFalse(engine.overBudget(20000000,2400));
        assertTrue(engine.overBudget(20000000,2400));
    }
}
