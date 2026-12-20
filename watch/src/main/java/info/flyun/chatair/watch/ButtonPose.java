package info.flyun.chatair.watch;

/** Centre-pivot transform. Never increase pre-existing clipping in a scrolling container. */
final class ButtonPose {
    float scale,shift;
    void fit(int size,int before,int after,float requested,float offset){
        float left=Math.max(0,before),right=Math.max(0,after);
        float growth=Math.min(Math.min(left,right),(requested-1)*size*.5f);
        scale=size<=0?1:1+2*growth/size;
        shift=Math.min(right-growth,Math.max(growth-left,offset));
    }
}
