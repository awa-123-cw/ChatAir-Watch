package info.flyun.chatair.watch;

/** A small separable binomial blur over opaque input. The bottom fades into the live rows. */
final class FrostBlur {
    private int[] scratch;

    private static int average(int a,int b,int c){
        int rb=((a&0xff00ff)+2*(b&0xff00ff)+(c&0xff00ff)+0x020002)>>2;
        int g=((a&0xff00)+2*(b&0xff00)+(c&0xff00)+0x0200)>>2;
        return (rb&0xff00ff)|(g&0xff00);
    }

    void filter(int[] pixels,int width,int height,float edge,float feather,boolean snow){
        if(scratch==null || scratch.length<pixels.length)scratch=new int[pixels.length];
        for(int pass=0;pass<2;pass++){
            for(int y=0;y<height;y++){
                int first=y*width,last=first+width-1;
                for(int x=first;x<=last;x++)
                    scratch[x]=average(pixels[Math.max(first,x-1)],pixels[x],pixels[Math.min(last,x+1)]);
            }
            for(int y=0;y<height;y++){
                int start=y*width,above=y>0?-width:0,below=y+1<height?width:0;
                for(int i=start;i<start+width;i++)
                    pixels[i]=average(scratch[i+above],scratch[i],scratch[i+below]);
            }
        }
        int tint=snow?0xf4f8ff:0x040911;
        for(int y=0;y<height;y++){
            // Keep contrast behind the glyphs but let the actual card colour through at the lip.
            float v=y+.5f;
            float lift=Orbit.smooth(v,edge*.44f,edge+feather*.42f);
            int ink=Math.round((snow?161:149)-96*lift);
            int opacity=Math.round(255*(1-Orbit.smooth(v,edge,edge+Math.max(1,feather))));
            int light=256-ink;
            for(int i=y*width;i<(y+1)*width;i++){
                int c=pixels[i];
                int rb=((c&0xff00ff)*light+(tint&0xff00ff)*ink)>>>8;
                int g=((c&0xff00)*light+(tint&0xff00)*ink)>>>8;
                pixels[i]=(opacity<<24)|(rb&0xff00ff)|(g&0xff00);
            }
        }
    }
}
