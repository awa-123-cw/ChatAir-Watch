package info.flyun.chatair.watch;

import static info.flyun.chatair.watch.Orbit.*;

/** Orthographic projection of two currents. Angles and offsets stay in material
 * space so moving the camera or compressing the sphere never moves the seams. */
final class OrbMesh {
    static final int N=32;
    private static final int SIDE=N+1, COUNT=SIDE*SIDE;
    private static final float[] X=new float[COUNT],Y=new float[COUNT],DEPTH=new float[COUNT];
    static {
        for(int j=0,k=0;j<=N;j++)for(int i=0;i<=N;i++,k++){
            float u=(2f*i/N-1)*1.04f,v=(2f*j/N-1)*1.04f;
            float r=(float)Math.sqrt(u*u+v*v);
            // Compress the outer latitudes, keeping a monotone projection outside
            // the limb for the small transparent guard band in each texture.
            float factor=1+.17f*Math.max(0,1-r*r);
            X[k]=u*factor;Y[k]=v*factor;
            DEPTH[k]=Math.max(0,1-X[k]*X[k]-Y[k]*Y[k]);
        }
    }
    final float[] vertices=new float[COUNT*2];
    private final float[] horiz=new float[SIDE],vert=new float[SIDE];

    void map(OrbFlow f,boolean front,float open,int look){
        float t=front?-1.35f*f.phase+2.08f:f.phase;
        float slow=front?f.tide*1.32f+1.73f:f.tide;
        float voice=f.energy*(.45f+.55f*f.answer);
        float lean=(front?.16f:.12f)*sin(slow*.93f)+.12f*cos(t*.76f);
        float curl=.44f*sin(t*.92f)+.29f*cos(slow*1.56f)+.33f*f.thinking-.21f*f.input;
        float shift=.105f*sin(t*.73f)+.035f*f.input;
        float rise=.106f*cos(slow*1.44f)-.11f*voice+.09f*f.input;
        if(look==0)lean+=.43f*sin(slow*.89f-.32f)+.12f*sin(t*1.26f);
        if(look==1){lean*=.47f;curl*=.38f;}
        if(look==2){lean=t*.27f;curl+=.32f;}
        if(look==3){lean*=.7f;curl*=.46f;rise*=.55f;shift*=.55f;}
        float cs=cos(lean),sn=sin(lean);
        float width=.092f+.016f*f.swell;
        for(int i=0;i<=N;i++){
            float u=2f*i/N-1;
            horiz[i]=shift+width*sin(3.32f*u+1.24f*t);
            vert[i]=rise+width*cos(3.85f*u+1.06f*slow);
        }
        // Rotate about the surface normal with a different speed at each depth.
        // The rational half-angle form avoids per-vertex trigonometry.
        float twist=(1-open)*(front?-.61f:.61f);
        for(int j=0,k=0;j<=N;j++)for(int i=0;i<=N;i++,k++){
            float z=DEPTH[k], a=z*z*(curl+twist)*.76f, m=1/(1+a*a);
            float s=2*a*m,c=(1-a*a)*m;
            float weight=z*z*(2-z);
            float x=X[k]+weight*horiz[j], y=Y[k]+weight*vert[i];
            float u=c*x-s*y,v=s*x+c*y;
            vertices[2*k]=100*(u*cs-v*sn);
            vertices[2*k+1]=100*(u*sn+v*cs);
        }
    }
}
