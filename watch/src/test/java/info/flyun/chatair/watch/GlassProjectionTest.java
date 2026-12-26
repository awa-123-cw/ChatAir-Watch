package info.flyun.chatair.watch;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public final class GlassProjectionTest {
    private final GlassOptics optics=new GlassOptics();
    private final int[] field=new int[GlassOptics.W*GlassOptics.H];
    private final int[] crop=new int[GlassOptics.MAX_W*GlassOptics.MAX_H];

    public GlassProjectionTest(){
        // Independent, high-contrast channels expose rounding and channel swaps.
        for(int i=0;i<field.length;i++){
            int x=i%GlassOptics.W,y=i/GlassOptics.W;
            field[i]=0xff000000|((89*x+13*y)&255)<<16|((31*x-101*y)&255)<<8|((57*x+67*y)&255);
        }
    }

    @Test public void fullColorProjectionSurvivesShrinkPressAndReversal(){
        // Reference checksums from the original full-RGB, three-ray projector.
        optics.project(field,crop,234,116,9.25f,36.75f,354,290,378,496,38,0,.4f,.1f);
        assertEquals(0x32c4807d,Arrays.hashCode(crop));
        int[] expanded=crop.clone();

        optics.project(field,crop,64,64,-2.25f,420.75f,79,79,378,496,39.5f,1,.8f,.16f);
        assertEquals(0xd18626c5,Arrays.hashCode(Arrays.copyOf(crop,64*64)));
        for(int i=64*64;i<crop.length;i++)assertEquals(expanded[i],crop[i]);

        optics.project(field,crop,232,72,12.5f,88.125f,297,91,378,496,44,.53f,.1f,.85f);
        assertEquals(0x32f6cf8e,Arrays.hashCode(Arrays.copyOf(crop,232*72)));
        optics.project(field,crop,234,116,9.25f,36.75f,354,290,378,496,38,0,.1f,.85f);
        assertArrayEquals(expanded,crop);
    }

    @Test public void unpressedInteriorUsesTwoEightBitInterpolationPasses(){
        // A half-pixel offset horizontally and 3/4 pixel vertically. Interpolate
        // channels independently so overflow in packed red/blue math is visible.
        optics.project(field,crop,234,116,.5f,.75f,234,116,378,496,0,0,0,0);
        for(int y=0;y<116;y++)for(int x=0;x<234;x++){
            int p=y*GlassOptics.W+x,q=p+GlassOptics.W;
            int color=0xff000000;
            for(int shift=0;shift<=16;shift+=8){
                int top=(((field[p]>>>shift)&255)+((field[p+1]>>>shift)&255))/2;
                int bottom=(((field[q]>>>shift)&255)+((field[q+1]>>>shift)&255))/2;
                color|=((top+3*bottom)/4)<<shift;
            }
            assertEquals(color,crop[y*234+x]);
        }
    }
}
