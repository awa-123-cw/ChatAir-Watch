package info.flyun.chatair.watch;

import static org.junit.Assert.*;
import org.junit.Test;

public final class OrbMeshTest {
    private static float orient(float[] v,int a,int b,int c){
        return (v[b]-v[a])*(v[c+1]-v[a+1])-(v[c]-v[a])*(v[b+1]-v[a+1]);
    }
    @Test public void projectedCurrentNeverFoldsAcrossVisibleTriangles(){
        OrbFlow f=new OrbFlow();OrbMesh mesh=new OrbMesh();
        for(int frame=0;frame<1200;frame++){
            f.advance(.033f,1,(frame%61)/60f,frame/75%5);
            for(int layer=0;layer<2;layer++){
                mesh.map(f,layer==1,(frame%121)/120f,frame/250%4);
                float[] v=mesh.vertices;
                int line=2*(OrbMesh.N+1);
                for(int j=0;j<OrbMesh.N;j++)for(int i=0;i<OrbMesh.N;i++){
                    int a=line*j+2*i;
                    if(Math.hypot(i+.5-OrbMesh.N*.5,j+.5-OrbMesh.N*.5)>OrbMesh.N*.51)continue;
                    if(!(orient(v,a,a+2,a+line)>0 && orient(v,a+2,a+line+2,a+line)>0))
                        fail("inverted mesh at frame "+frame+" cell "+i+","+j+" layer "+layer);
                }
            }
        }
    }
    @Test public void voiceAndForegroundUseIndependentCurrents(){
        OrbFlow f=new OrbFlow();OrbMesh m=new OrbMesh();
        m.map(f,false,1,0);float[] before=m.vertices.clone();
        m.map(f,true,1,0);int pivot=OrbMesh.N*(OrbMesh.N+2);
        assertTrue(Math.hypot(m.vertices[pivot]-before[pivot],m.vertices[pivot+1]-before[pivot+1])>4);
        f.energy=f.swell=f.answer=1;
        m.map(f,false,1,0);assertTrue(Math.hypot(m.vertices[pivot]-before[pivot],m.vertices[pivot+1]-before[pivot+1])>4);
    }
}
