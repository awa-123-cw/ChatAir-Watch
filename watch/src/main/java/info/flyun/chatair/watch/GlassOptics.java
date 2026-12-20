package info.flyun.chatair.watch;

/** Inverse map of a rounded lens. Based on the rolled-edge model in Qyin24 GlassStudio
 * (MIT, see assets/Qyin24-MIT.txt). The same path runs on API 23 and newer. */
final class GlassOptics {
    static final int W=378,H=496,MAX_W=234,MAX_H=116;
    private static float clamp(float n,float lo,float hi){return Math.max(lo,Math.min(hi,n));}
    static float curve(float t){
        t=clamp(t,0,1);
        float arc=t*(1+.68f*(1-t));
        return 1-(float)Math.sqrt(Math.max(0,1-arc*arc));
    }
    // Interpolate two channels in parallel with 8 bits of fractional precision.
    private static int blend(int a,int b,int t){
        int redBlue=((a&0xff00ff)*(256-t)+(b&0xff00ff)*t)>>>8;
        int green=((a&0xff00)*(256-t)+(b&0xff00)*t)>>>8;
        return 0xff000000|(redBlue&0xff00ff)|(green&0xff00);
    }
    private static int read(int[] input,float x,float y){
        x=clamp(x,0,W-1.001f);y=clamp(y,0,H-1.001f);
        int col=(int)x,row=(int)y,index=row*W+col,dx=(int)((x-col)*256);
        return blend(blend(input[index],input[index+1],dx),blend(input[index+W],input[index+W+1],dx),
                (int)((y-row)*256));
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
        int cursor=0;
        for(int row=0;row<rows;row++){
            float y=(row+.5f)*stepY,dy=y-clamp(y,radius,h-radius),ty=y-fy*h;
            for(int col=0;col<cols;col++){
                float x=(col+.5f)*stepX,dx=x-clamp(x,radius,w-radius),tx=x-fx*w;
                float dist=(float)Math.sqrt(dx*dx+dy*dy);
                // No dispersed ray can be visible outside the clip and its filter footprint.
                if(dist>outside){output[cursor++]=input[0];continue;}
                float local=pull*Math.max(0,1-(tx*tx+ty*ty)*falloff);
                float u=left+x-tx*local,v=top+y-ty*local;
                if(dist<=radius-thickness || dist<.01f){
                    output[cursor++]=read(input,u*sx-.5f,v*sy-.5f);
                    continue;
                }
                // Sample backwards from a fixed silhouette. Forward meshes pin the outermost
                // vertices to the contour, suppressing the strongest part of the refraction.
                float roll=curve(1-(radius-dist)/thickness)/dist;
                float nx=dx*roll*sx,ny=dy*roll*sy;
                u=u*sx-.5f-nx*travel;v=v*sy-.5f-ny*travel;
                int center=read(input,u,v);
                if(roll*dist>.07f){
                    int red=read(input,u-nx*spread,v-ny*spread);
                    int blue=read(input,u+nx*spread,v+ny*spread);
                    center=(red&0xff0000)|(center&0xff00ff00)|(blue&255);
                }
                output[cursor++]=center;
            }
        }
    }
}
