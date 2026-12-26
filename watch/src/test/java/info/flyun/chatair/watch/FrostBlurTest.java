package info.flyun.chatair.watch;

import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public final class FrostBlurTest {
    @Test public void aMovingMarkDiffusesInBothAxesAndClearsOnReturn(){
        FrostBlur blur=new FrostBlur();
        int[] image=new int[16*20];
        int center=16*5+8;
        image[center]=0xffffffff;
        blur.filter(image,16,20,16,3,false);
        int mid=image[center]&255,side=image[center+1]&255;
        assertTrue(mid>side && side>(image[center+4]&255));
        assertEquals(image[center-1],image[center+1]);
        assertEquals(image[center+1],image[center+16]);
        Arrays.fill(image,0xff000000);
        blur.filter(image,16,20,16,3,false);
        assertEquals(image[center+4],image[center]);
    }

    @Test public void cardHueAndEdgeFadeSurviveResizing(){
        FrostBlur blur=new FrostBlur();
        for(int w:new int[]{128,1,86,96})for(boolean snow:new boolean[]{false,true}){
            int[] pixels=new int[w*30];
            Arrays.fill(pixels,0xffff0020);
            blur.filter(pixels,w,30,18,6,snow);
            int last=255;
            for(int i=0;i<30;i++){
                int value=pixels[i*w],alpha=value>>>24;
                assertEquals(value,pixels[(i+1)*w-1]);
                assertTrue(alpha<=last);
                assertTrue((value>>16&255)>(value&255));
                if(i<18)assertEquals(255,alpha);
                if(i>=24)assertEquals(0,alpha);
                last=alpha;
            }
            assertTrue((pixels[21*w]>>>24)>0 && (pixels[21*w]>>>24)<255);
        }
    }
}
