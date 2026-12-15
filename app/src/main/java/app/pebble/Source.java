package app.pebble;

import android.content.*;
import android.database.Cursor;
import android.graphics.*;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Environment;
import android.provider.*;
import androidx.media3.common.*;
import androidx.media3.effect.ScaleAndRotateTransformation;
import androidx.media3.transformer.*;
import java.io.*;
import java.util.Collections;
import static android.media.MediaMetadataRetriever.*;

@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
final class Source {
    Uri uri;
    String name;
    long bytes, duration, position;
    int width, height;
    boolean picture, sound;
    boolean film() { return !picture && width>0; }
    String suffix() { return picture ? "jpg" : film() ? "mp4" : "m4a"; }
    Plan plan(int q) { return new Plan(q,width,height,bytes,duration,sound); }

    static Source open(Context context, Uri uri) throws IOException {
        Source s=new Source();
        s.uri=uri;
        ContentResolver cr=context.getContentResolver();
        try(Cursor c=cr.query(uri,new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE},null,null,null)){
            if(c!=null && c.moveToFirst()){
                s.name=c.getString(0);
                s.bytes=c.getLong(1);
            }
        }
        if(s.name==null) s.name="Media";
        s.picture=String.valueOf(cr.getType(uri)).startsWith("image/");
        if(s.picture) return s;
        try(MediaMetadataRetriever r=new MediaMetadataRetriever()){
            r.setDataSource(context,uri);
            s.duration=Long.parseLong(r.extractMetadata(METADATA_KEY_DURATION));
            s.sound="yes".equals(r.extractMetadata(METADATA_KEY_HAS_AUDIO));
            if("yes".equals(r.extractMetadata(METADATA_KEY_HAS_VIDEO))){
                s.width=Integer.parseInt(r.extractMetadata(METADATA_KEY_VIDEO_WIDTH));
                s.height=Integer.parseInt(r.extractMetadata(METADATA_KEY_VIDEO_HEIGHT));
                if(s.duration>Plan.CLIP) s.position=Plan.motion(s.duration,ms->{
                    try {
                        Bitmap frame=r.getScaledFrameAtTime(ms*1000,OPTION_CLOSEST,64,36);
                        if(frame==null) return null;
                        int[] pixels=new int[frame.getWidth()*frame.getHeight()];
                        frame.getPixels(pixels,0,frame.getWidth(),0,0,frame.getWidth(),frame.getHeight());
                        frame.recycle();
                        return pixels;
                    } catch(RuntimeException ignored){ return null; }
                });
            }
            if(s.duration<=0 || (!s.sound && !s.film())) throw new IOException();
        }
        return s;
    }

    void jpeg(Context context, int q, File output) throws IOException {
        Bitmap bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.getContentResolver(),uri),
                (decoder, info, src)->{
                    if(info.isAnimated()) throw new IllegalArgumentException("Animated image");
                    int w=info.getSize().getWidth(), h=info.getSize().getHeight();
                    double scale=Math.min(1,Plan.IMAGES[q]/(double)Math.max(w,h));
                    scale=Math.min(scale,Math.sqrt(16000000.0/w/h));
                    decoder.setTargetSize(Math.max(1,(int)(w*scale)),Math.max(1,(int)(h*scale)));
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    decoder.setMutableRequired(true);
                    decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB));
                });
        try(FileOutputStream out=new FileOutputStream(output)){
            if(bitmap.hasAlpha()) new Canvas(bitmap).drawColor(Color.WHITE,PorterDuff.Mode.DST_OVER);
            if(!bitmap.compress(Bitmap.CompressFormat.JPEG,Plan.JPEG[q],out)) throw new IOException();
        } finally { bitmap.recycle(); }
    }

    Transformer encoder(Context context, Plan p, Transformer.Listener listener){
        DefaultEncoderFactory.Builder factory=new DefaultEncoderFactory.Builder(context);
        if(sound) factory.setRequestedAudioEncoderSettings(new AudioEncoderSettings.Builder()
                .setBitrate(p.audio).build());
        if(film()) factory.setRequestedVideoEncoderSettings(new VideoEncoderSettings.Builder()
                .setBitrate(p.video).build());
        Transformer.Builder builder=new Transformer.Builder(context).setEncoderFactory(factory.build())
                .addListener(listener);
        if(sound) builder.setAudioMimeType(MimeTypes.AUDIO_AAC);
        if(film()) builder.setVideoMimeType(MimeTypes.VIDEO_H264);
        return builder.build();
    }

    EditedMediaItem item(Plan p, boolean preview){
        MediaItem.Builder media=new MediaItem.Builder().setUri(uri);
        if(preview && duration>Plan.CLIP) {
            MediaItem.ClippingConfiguration.Builder clip=new MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(position);
            if(position+Plan.CLIP<duration) clip.setEndPositionMs(position+Plan.CLIP);
            media.setClippingConfiguration(clip.build());
        }
        EditedMediaItem.Builder edit=new EditedMediaItem.Builder(media.build());
        if(film() && p.edge<Math.max(width,height)){
            float ratio=(float)p.edge/Math.max(width,height);
            edit.setEffects(new Effects(Collections.emptyList(),Collections.singletonList(
                    new ScaleAndRotateTransformation.Builder().setScale(ratio,ratio).build())));
        }
        return edit.build();
    }

    Uri save(ContentResolver cr, File file) throws IOException {
        ContentValues v=new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME,name.replaceFirst("\\.[^.]+$","")+" - Pebble."+suffix());
        v.put(MediaStore.MediaColumns.RELATIVE_PATH,Environment.DIRECTORY_DOWNLOADS+"/Pebble");
        v.put(MediaStore.MediaColumns.MIME_TYPE,picture?"image/jpeg":film()?"video/mp4":"audio/mp4");
        v.put(MediaStore.MediaColumns.IS_PENDING,1);
        Uri dest=cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);
        if(dest==null) throw new IOException();
        try {
            try(OutputStream out=cr.openOutputStream(dest); InputStream in=new FileInputStream(file)){
                byte[] buffer=new byte[65536];
                for(int n;(n=in.read(buffer))!=-1;) out.write(buffer,0,n);
            }
            v.clear();
            v.put(MediaStore.MediaColumns.IS_PENDING,0);
            if(cr.update(dest,v,null,null)==0) throw new IOException();
            return dest;
        } catch(Exception e){ cr.delete(dest,null,null); throw e; }
    }
}
