package info.flyun.chatair.watch;

import org.junit.Test;
import static org.junit.Assert.*;

public final class OrbitTest {
    @Test public void unsetOrUnknownStyleFallsBackToSpiral(){
        assertEquals(Orbit.SPIRAL,Orbit.style(-1));
        assertEquals(Orbit.SPIRAL,Orbit.style(3));
        assertEquals("螺旋星轨",Orbit.NAMES[Orbit.style(Integer.MAX_VALUE)]);
        for(int i=0;i<Orbit.NAMES.length;i++)assertEquals(i,Orbit.style(i));
    }
    @Test public void allStrandsStartOnTheStraightenedWave(){
        Orbit p=new Orbit();
        for(int style=0;style<3;style++)for(int s=0;s<2;s++){
            p.set(style,.26f,0);
            for(int i=-12;i<=12;i++){
                float u=i/12f;
                p.at(u,s,.9f);
                assertEquals(u,p.x,.0001f);
                assertEquals(0,p.y,.0001f);
                assertEquals(0,p.z,.0001f);
            }
        }
    }
    @Test public void wovenSurfaceIsSphericalBeforeTheGlowReachesFullOpacity(){
        Orbit p=new Orbit();
        for(int style=0;style<3;style++)for(int s=0;s<2;s++){
            p.set(style,.75f,.5f);
            for(int i=-32;i<=32;i++){
                p.at(i/32f,s,-.73f);
                assertEquals(1,p.x*p.x+p.y*p.y+p.z*p.z,.00001f);
            }
        }
    }
    @Test public void noDiscontinuityOrOutOfBoundsAtAnyTransition(){
        Orbit p=new Orbit();
        for(int style=0;style<3;style++)for(int s=0;s<2;s++)for(int i=-8;i<=8;i++){
            float x=0,y=0,z=0;
            for(int n=0;n<=1000;n++){
                p.set(style,n*.001f,.52f);
                p.at(i/8f,s,.83f);
                assertTrue(p.x*p.x+p.y*p.y+p.z*p.z<1.01f);
                if(n!=0){
                    float dx=x-p.x,dy=y-p.y,dz=z-p.z;
                    assertTrue(dx*dx+dy*dy+dz*dz<.025f*.025f);
                }
                x=p.x;y=p.y;z=p.z;
            }
        }
    }
    @Test public void sharedEndpointsAndDistinctDepthGiveSpiralItsWeave(){
        Orbit p=new Orbit();p.set(Orbit.SPIRAL,.71f,.37f);
        for(int end=-1;end<=1;end+=2){
            p.at(end,0,0);float x=p.x,y=p.y;
            p.at(end,1,0);
            assertEquals(x,p.x,.0001f);assertEquals(y,p.y,.0001f);
        }
        p.at(0,0,0);float depth=p.z;
        p.at(0,1,0);
        assertTrue(Math.abs(depth)>.1f);
        assertEquals(-depth,p.z,.00001f);
    }
}
