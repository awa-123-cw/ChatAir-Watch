package info.flyun.chatair.watch;

/** Inverse map of a rounded lens. Based on the rolled-edge model in Qyin24 GlassStudio
 * (MIT, see assets/Qyin24-MIT.txt). The same path runs on API 23 and newer. */
final class GlassOptics {
    static final int W=378,H=496,MAX_W=234,MAX_H=116;
    // The field owns one projector on the UI thread. Reuse the per-column
    // scratch space even as the active grid changes size.
    private final float[] sampleX=new float[MAX_W],edgeX=new float[MAX_W],sideRoll=new float[MAX_W];
    private final int[] baseX=new int[MAX_W];
    private static float clamp(float n,float lo,float hi){return Math.max(lo,Math.min(hi,n));}
    static float curve(float t){
        t=clamp(t,0,1);
        float arc=t*(1+.68f*(1-t));
        return 1-(float)Math.sqrt(Math.max(0,1-arc*arc));
    }
    // Interpolate two channels in parallel with 8 bits of fractional precision.
    private static int blend(int a,int b,int t){
        int redBlue=lerp(a&0xff00ff,b&0xff00ff,t);
        int green=lerp(a&0xff00,b&0xff00,t);
        return 0xff000000|(redBlue&0xff00ff)|(green&0xff00);
    }
    // The original filter truncates the fractional coordinates to eight bits.
    // Clamp after conversion so the next texel always exists, including off-screen.
    private static int fixed(float n,int size){
        return Math.max(0,Math.min((size-1)*256-1,(int)(n*256)));
    }
    private static int read(int[] input,int x,int y){
        int index=(y>>>8)*W+(x>>>8),dx=x&255;
        return blend(blend(input[index],input[index+1],dx),blend(input[index+W],input[index+W+1],dx),y&255);
    }
    private static int lerp(int a,int b,int t){
        // For packed red/blue, any overflow ends up in the discarded alpha byte.
        return a+(((b-a)*t)>>8);
    }
    // Dispersed rays contribute a single channel each. Keep both interpolation
    // passes (and their rounding) without computing the other six channels.
    private static int channel(int[] input,float u,float v,int shift){
        int x=fixed(u,W),y=fixed(v,H),i=(y>>>8)*W+(x>>>8),dx=x&255;
        int top=lerp((input[i]>>>shift)&255,(input[i+1]>>>shift)&255,dx);
        int bottom=lerp((input[i+W]>>>shift)&255,(input[i+W+1]>>>shift)&255,dx);
        return lerp(top,bottom,y&255)<<shift;
    }
    private static float edgeRoll(float dist,float radius,float thickness){
        if(dist<=radius-thickness || dist<.01f)return 0;
        return curve(1-(radius-dist)/thickness)/dist;
    }
    void project(int[] input,int[] output,int cols,int rows,float left,float top,float w,float h,
                 int sw,int sh,float corner,float press,float fx,float fy){
        float sx=W/(float)sw,sy=H/(float)sh;
        float radius=Math.min(corner,Math.min(w,h)*.5f);
        float thickness=Math.max(1,Math.min(radius*.63f,26/sy)*(1+.20f*press));
        float travel=Math.min(.89f*radius,39/sy)*(1+.15f*press);
        float spread=Math.min(radius*.066f,2.3f/sy)*(1+press*.25f);
        float pull=press*.14f,falloff=1/Math.max(1,h*h);
        float stepX=w/cols,stepY=h/rows;
        float outside=radius+2*Math.max(stepX,stepY);
        // Straight sides share their normal along the whole column or row. Only
        // rounded corners need a two-dimensional distance for every sample.
        for(int col=0;col<cols;col++){
            float x=(col+.5f)*stepX,dx=x-clamp(x,radius,w-radius);
            sampleX[col]=x;edgeX[col]=dx;
            baseX[col]=fixed((left+x)*sx-.5f,W);
            sideRoll[col]=edgeRoll(Math.abs(dx),radius,thickness);
        }
        int cursor=0;
        for(int row=0;row<rows;row++){
            float y=(row+.5f)*stepY,dy=y-clamp(y,radius,h-radius),ty=y-fy*h;
            float rowDist=Math.abs(dy),rowRoll=edgeRoll(rowDist,radius,thickness);
            int baseY=fixed((top+y)*sy-.5f,H);
            for(int col=0;col<cols;col++){
                float x=sampleX[col],dx=edgeX[col];
                float dist=rowDist,roll=rowRoll;
                if(dy==0){
                    dist=Math.abs(dx);roll=sideRoll[col];
                }else if(dx!=0){
                    dist=(float)Math.sqrt(dx*dx+dy*dy);
                    // No ray can be visible outside the clip and its filter footprint.
                    if(dist>outside){output[cursor++]=input[0];continue;}
                    roll=edgeRoll(dist,radius,thickness);
                }
                if(press==0 && roll==0){
                    output[cursor++]=read(input,baseX[col],baseY);
                    continue;
                }
                float u=left+x,v=top+y;
                if(press!=0){
                    float tx=x-fx*w;
                    float local=pull*Math.max(0,1-(tx*tx+ty*ty)*falloff);
                    u-=tx*local;v-=ty*local;
                }
                // Sample backwards from a fixed silhouette. Forward meshes pin the outermost
                // vertices to the contour, suppressing the strongest part of the refraction.
                float nx=dx*roll*sx,ny=dy*roll*sy;
                u=u*sx-.5f-nx*travel;v=v*sy-.5f-ny*travel;
                if(roll*dist>.07f){
                    output[cursor++]=0xff000000|channel(input,u-nx*spread,v-ny*spread,16)
                            |channel(input,u,v,8)|channel(input,u+nx*spread,v+ny*spread,0);
                }else output[cursor++]=read(input,fixed(u,W),fixed(v,H));
            }
        }
    }
}
