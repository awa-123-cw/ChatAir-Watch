package info.flyun.chatair.watch;

import android.graphics.*;
import android.util.Base64;
import android.util.Base64InputStream;
import com.google.gson.JsonObject;
import java.io.*;
import okhttp3.*;
import okio.BufferedSource;
import okio.ByteString;

final class Artwork {
    static final String[] RATIOS={"1:1","3:4","4:3","9:16","16:9"};
    static final String[][] SIZES={
            {"2768x2768","2048x2048","1024x1024"},
            {"2400x3200","1536x2048","768x1024"},
            {"3200x2400","2048x1536","1024x768"},
            {"2016x3584","1152x2048","864x1536"},
            {"3584x2016","2048x1152","1536x864"}};
    static JsonObject payload(String model,String text,String size){
        JsonObject params=new JsonObject();
        params.addProperty("model",model);params.addProperty("prompt",text);
        params.addProperty("size",size);params.addProperty("n",1);
        params.addProperty("complexity","high");params.addProperty("quality","max");
        return params;
    }
    // This endpoint returns a JSON string containing a single Base64 image. Read it in blocks,
    // stopping at its closing quote. The payload need never exist as a Java String.
    static InputStream encoded(BufferedSource source) throws IOException{
        ByteString key=ByteString.encodeUtf8("\"b64_json\"");
        long start=0;
        while(true){
            long pos=source.indexOf((byte)'"',start,65536);
            if(pos<0)throw new ServiceApi.Failure("未返回图片，请检查生图模型");
            if(source.rangeEquals(pos,key)){source.skip(pos+key.size());break;}
            start=pos+1;
        }
        for(char expected:new char[]{':','"'}){
            int value;
            do{value=source.readByte();}while(Character.isWhitespace(value));
            if(value!=expected)throw new IOException();
        }
        return new InputStream(){
            long total;
            boolean closed;
            final byte[] one=new byte[1];
            @Override public int read()throws IOException{return read(one,0,1)<0?-1:one[0]&255;}
            @Override public int read(byte[] b,int off,int length)throws IOException{
                if(closed)return -1;
                if(length==0)return 0;
                int count=0;
                while(count<length){
                    if(!source.request(1))throw new EOFException();
                    int n=(int)Math.min(source.getBuffer().size(),length-count);
                    int read=source.read(b,off+count,n);
                    if(read<=0)throw new EOFException();
                    total+=read;
                    if(total>48L*1024*1024)throw new ServiceApi.Failure("图片超出手表处理范围");
                    int end=off+count+read;
                    for(int i=off+count;i<end;i++){
                        byte v=b[i];
                        if(v=='"'){closed=true;return count==0?-1:count;}
                        if(v=='\\'){
                            if(i+1<end)v=b[++i];else v=source.readByte();
                            if(v=='n'||v=='r')continue;
                            if(v!='/')throw new IOException();
                        }
                        b[off+count++]=v;
                    }
                }
                return count;
            }
        };
    }
    private Artwork(){}
    static File file(MainActivity ui){return new File(ui.getFilesDir(),"last-artwork");}
    static void generate(MainActivity ui,ServiceApi job,String prompt,String size)throws Exception{
        String base=ui.db.base("image"),model=ui.db.model("image");
        Request r=ServiceApi.auth(ServiceApi.endpoint(base,"images/generations"),"image",ui.db.readKey("image",base))
                .post(RequestBody.create(MediaType.parse("application/json"),payload(model,prompt,size).toString())).build();
        File tmp=File.createTempFile("art-",".part",ui.getFilesDir());
        try{
            try(Response response=job.execute(r,true);
                InputStream input=new Base64InputStream(encoded(response.body().source()),Base64.DEFAULT);
                OutputStream out=new BufferedOutputStream(new FileOutputStream(tmp))){
                byte[] data=new byte[16384];
                for(int n;(n=input.read(data))!=-1;){
                    if(job.cancelled())throw new InterruptedIOException();
                    out.write(data,0,n);
                }
            }
            bounds(tmp);
            if(job.cancelled())return;
            if(!tmp.renameTo(file(ui)))throw new ServiceApi.Failure("保存失败，请检查可用空间");
        }finally{if(tmp.exists())tmp.delete();}
    }
    static BitmapFactory.Options bounds(File file)throws IOException{
        BitmapFactory.Options opt=new BitmapFactory.Options();
        opt.inJustDecodeBounds=true;
        BitmapFactory.decodeFile(file.getPath(),opt);
        if(opt.outWidth<=0||opt.outHeight<=0 || (long)opt.outWidth*opt.outHeight>64000000)
            throw new ServiceApi.Failure("图片尺寸无效或超出范围");
        return opt;
    }
    static Bitmap preview(File file,BitmapFactory.Options opt)throws IOException{
        opt.inJustDecodeBounds=false;
        opt.inSampleSize=1;
        while(Math.max(opt.outWidth,opt.outHeight)/opt.inSampleSize>960)opt.inSampleSize*=2;
        Bitmap result=BitmapFactory.decodeFile(file.getPath(),opt);
        if(result==null)throw new ServiceApi.Failure("图片解码失败");
        return result;
    }
}
