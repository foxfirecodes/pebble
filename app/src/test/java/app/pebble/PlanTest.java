package app.pebble;

import org.junit.Test;
import static org.junit.Assert.*;

public class PlanTest {
    @Test public void stopsAtFirstMotion(){
        int[] calls={0};
        long start=Plan.motion(900000, ms->{
            calls[0]++;
            return new int[]{ms<15000?0:0xffffff};
        });
        assertEquals(10000,start);
        assertEquals(4,calls[0]);
    }
    @Test public void respectsTimeAndFrameBudget(){
        int[] calls={0};
        assertEquals(0,Plan.motion(3600000, ms->{
            assertEquals(5000L*calls[0]++,ms);
            return new int[]{0};
        }));
        assertEquals(36,calls[0]);
        calls[0]=0;
        Plan.motion(9100, ms->{calls[0]++; return new int[]{0};});
        assertEquals(2,calls[0]);
    }
    @Test public void ignoresNoise(){
        int[] a=new int[100],b=new int[100];
        java.util.Arrays.fill(b,0x101010);
        java.util.Arrays.fill(b,0,7,0xffffff);
        assertFalse(Plan.changed(a,b));
        b[7]=0xffffff;
        assertTrue(Plan.changed(a,b));
    }
    @Test public void scrubBounds(){
        assertEquals(0,Plan.start(500,2000));
        assertEquals(6000,Plan.start(11000,11000));
        assertEquals(1750,Plan.start(1750,11000));
    }
    @Test public void increasingEstimates(){
        long video=0,audio=0;
        for(int i=0;i<5;i++){
            Plan v=new Plan(i,1920,1080,80000000,60000,true);
            Plan a=new Plan(i,0,0,1800000,60000,true);
            assertTrue(video<v.estimate && audio<a.estimate);
            video=v.estimate;audio=a.estimate;
            assertTrue(v.edge<=1920);
        }
    }
}
