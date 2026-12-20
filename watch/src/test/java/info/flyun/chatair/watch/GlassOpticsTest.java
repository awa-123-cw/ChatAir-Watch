package info.flyun.chatair.watch;

import org.junit.Test;
import static org.junit.Assert.*;

public final class GlassOpticsTest {
    // A neutral ramp makes channel separation measurable independently of the cyan artwork.
    private final int[] field=new int[GlassOptics.W*GlassOptics.H];
    private final int[] lens=new int[160*80];
    private final GlassOptics optics=new GlassOptics();
    private void render(float press){
        for(int i=0;i<field.length;i++)field[i]=0xff000000|((i/GlassOptics.W)%256)*0x010101;
        optics.project(field,lens,160,80,40,80,160,80,378,496,40,press,.3f,.2f);
    }
    @Test public void centerPreservesRegistrationAndRimBendsInward(){
        render(0);
        assertEquals(0xff787878,lens[40*160+80]);
        assertTrue((lens[80]&255)>100);
        assertTrue((lens[79*160+80]&255)<140);
        assertTrue((lens[2]&255)<(lens[80]&255));
    }
    @Test public void dispersionIsDirectionalAndConfinedToTheRolledEdge(){
        render(0);
        int top=lens[80],bottom=lens[79*160+80];
        int split=(top>>16&255)-(top&255);
        assertTrue(split>=2 && split<=6);
        assertTrue((bottom>>16&255)<(bottom&255));
        for(int y=28;y<=52;y++){
            int rgb=lens[y*160+80];
            assertEquals(rgb&255,(rgb>>16)&255);
        }
    }
    @Test public void fingerBendsTheRaysAndReleaseIsReversible(){
        render(0);int[] resting=lens.clone();
        render(1);assertNotEquals(resting[80],lens[80]);
        render(0);assertArrayEquals(resting,lens);
    }
    @Test public void scrolledAndTransformedCropsClampAtAllEdges(){
        java.util.Arrays.fill(field,0xff518496);
        for(int x:new int[]{-220,0,350})for(int y:new int[]{-200,0,500}){
            optics.project(field,lens,160,80,x,y,162,76,378,496,40,1,1,0);
            for(int rgb:lens)assertEquals(0xff518496,rgb);
        }
    }
    @Test public void everySpringPositionFitsAndIsSymmetric(){
        ButtonPose pose=new ButtonPose();
        for(int size:new int[]{58,85,155,326})for(int before:new int[]{0,1,6,26})
            for(int after:new int[]{0,1,12,33})for(int i=-20;i<=100;i++)for(int dir:new int[]{-1,1}){
                float scale=1+.06f*i/100,shift=dir*.07f*i;
                pose.fit(size,before,after,scale,shift);
                float extra=(pose.scale-1)*size*.5f;
                assertTrue(pose.shift-extra>=-before-.0001f);
                assertTrue(pose.shift+extra<=after+.0001f);
                float moved=pose.shift;
                pose.fit(size,after,before,scale,-shift);assertEquals(-moved,pose.shift,.0001f);
            }
    }
}
