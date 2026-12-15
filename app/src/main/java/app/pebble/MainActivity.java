package app.pebble;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.widget.*;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.view.*;
import androidx.media3.transformer.*;
import com.google.android.material.R.attr;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.color.*;
import com.google.android.material.progressindicator.CircularProgressIndicator;
import com.google.android.material.slider.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
public class MainActivity extends AppCompatActivity {
    static final int MATCH=-1, WRAP=-2;
    static final String[] LEVELS={"Low","Light","Balanced","Fine","High"};
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final Handler main=new Handler(Looper.getMainLooper());
    final ActivityResultLauncher<String[]> picker=registerForActivityResult(
            new ActivityResultContracts.OpenDocument(),uri->{ if(uri!=null) open(uri); });
    final OnBackPressedCallback collapse=new OnBackPressedCallback(false){
        public void handleOnBackPressed(){ expand(false); }
    };
    Source source;
    int quality=2, generation;
    Future<?> work;
    File sample, writing;
    Transformer transformer;
    boolean exporting, copying, ready;
    Uri saved;

    LinearLayout page, header, controls, timeline, welcome;
    FrameLayout preview;
    TextView name, details, level, size, status, time, badge;
    ImageView poster;
    MaterialButton choose, action, close, playback;
    Slider qualityBar, scrub;
    CircularProgressIndicator spinner;
    VideoView video;
    int playbackSession;
    MediaPlayer player;
    int ink, muted, accent, tint, onTint, panel;

    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    int color(int id){return MaterialColors.getColor(this,id,"Pebble");}
    GradientDrawable round(int bg,int radius){
        GradientDrawable d=new GradientDrawable();
        d.setCornerRadius(dp(radius)); d.setColor(bg); return d;
    }
    <T extends View> T add(LinearLayout parent,T view,int w,int h,int gap){
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(w,h);
        if(w==0) p.weight=1;
        p.topMargin=dp(gap);
        parent.addView(view,p); return view;
    }
    LinearLayout column(){
        LinearLayout v=new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL); v.setGravity(Gravity.CENTER_HORIZONTAL);
        return v;
    }
    LinearLayout row(LinearLayout parent,int gap){
        LinearLayout v=add(parent,new LinearLayout(this),MATCH,WRAP,gap);
        v.setGravity(Gravity.CENTER_VERTICAL); return v;
    }
    TextView label(LinearLayout parent,String text,int sp,int fg,int w,int gap){
        TextView t=add(parent,new TextView(this),w,WRAP,gap);
        t.setTextSize(sp); t.setTextColor(fg); t.setText(text);
        if(sp>=17)t.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        return t;
    }
    MaterialButton button(String title,View.OnClickListener listener){
        MaterialButton b=new MaterialButton(this);
        b.setText(title); b.setAllCaps(false); b.setOnClickListener(listener); return b;
    }
    void pick(){picker.launch(new String[]{"audio/*","video/*","image/*"});}
    void show(View v,boolean yes){v.setVisibility(yes?View.VISIBLE:View.GONE);}

    @Override protected void onCreate(Bundle state){
        DynamicColors.applyToActivityIfAvailable(this);
        super.onCreate(state);
        WindowCompat.setDecorFitsSystemWindows(getWindow(),false);
        getOnBackPressedDispatcher().addCallback(this,collapse);
        ink=color(attr.colorOnSurface); muted=color(attr.colorOnSurfaceVariant);
        panel=color(attr.colorSurfaceContainer); accent=color(attr.colorPrimary);
        tint=color(attr.colorPrimaryContainer); onTint=color(attr.colorOnPrimaryContainer);
        ScrollView scroll=new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(color(attr.colorSurface));
        ViewCompat.setOnApplyWindowInsetsListener(scroll,(v,in)->{
            androidx.core.graphics.Insets i=in.getInsets(WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout());
            v.setPadding(i.left,i.top,i.right,i.bottom); return in;
        });
        page=column();
        page.setPadding(dp(20),dp(10),dp(20),dp(24));
        scroll.addView(page,new FrameLayout.LayoutParams(MATCH,WRAP,Gravity.CENTER_HORIZONTAL));
        setContentView(scroll);
        header=row(page,0);
        ImageView logo=add(header,new ImageView(this),dp(36),dp(36),0);
        logo.setImageResource(R.drawable.pebble);
        label(header,"  Pebble",24,ink,0,0);
        choose=add(header,button("Change",v->pick()),WRAP,dp(52),0);
        close=add(page,button("Done",v->expand(false)),WRAP,dp(52),0);
        welcome=add(page,column(),MATCH,WRAP,24);
        welcome.setBackground(round(tint,32));
        welcome.setPadding(dp(12),dp(42),dp(12),dp(42));
        add(welcome,new Artwork(),MATCH,dp(145),0);
        label(welcome,"Choose a file",27,onTint,WRAP,18);
        label(welcome,"Video, audio or image",15,onTint,WRAP,6);
        add(welcome,button("Browse",v->pick()),dp(196),dp(62),28);

        name=label(page,"",18,ink,MATCH,20);
        name.setMaxLines(1); name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        details=label(page,"",14,muted,MATCH,3);
        preview=add(page,new FrameLayout(this),MATCH,dp(236),18);
        preview.setBackground(round(0xFF191D1F,26)); preview.setClipToOutline(true);
        poster=new ImageView(this);
        poster.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.addView(poster,new FrameLayout.LayoutParams(MATCH,MATCH));
        spinner=new CircularProgressIndicator(this);
        spinner.setIndicatorColor(0xFFB4D8CF);
        preview.addView(spinner,new FrameLayout.LayoutParams(WRAP,WRAP,Gravity.CENTER));
        badge=new TextView(this); badge.setTextColor(Color.WHITE);
        badge.setBackground(round(0xCA14211E,32)); badge.setTextSize(14);
        badge.setPadding(dp(17),dp(10),dp(17),dp(10));
        FrameLayout.LayoutParams tag=new FrameLayout.LayoutParams(WRAP,WRAP,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);
        tag.bottomMargin=dp(14); preview.addView(badge,tag);
        preview.setOnClickListener(v->{if(!exporting && source!=null)expand(!collapse.isEnabled());});
        preview.setContentDescription("Expand preview");

        timeline=add(page,column(),MATCH,WRAP,10);
        time=label(timeline,"",15,ink,WRAP,4);
        scrub=add(timeline,new Slider(this),MATCH,WRAP,0);
        scrub.setContentDescription("Preview start");
        scrub.setLabelBehavior(LabelFormatter.LABEL_GONE);
        scrub.addOnChangeListener((bar,value,user)->{
            if(!user)return;
            source.position=Plan.start(Math.round(value),source.duration);
            updateTime(); requestPreview(320);
        });
        playback=add(timeline,button("Play",v->toggle()),WRAP,dp(54),4);
        controls=add(page,column(),MATCH,WRAP,16);
        controls.setBackground(round(panel,26));
        controls.setPadding(dp(18),dp(18),dp(18),dp(18));
        LinearLayout rating=row(controls,0);
        label(rating,"Quality",18,ink,0,0);
        level=label(rating,"Balanced",15,accent,WRAP,0);
        qualityBar=add(controls,new Slider(this),MATCH,WRAP,8);
        qualityBar.setContentDescription("Compression quality");
        qualityBar.setValueTo(4); qualityBar.setStepSize(1); qualityBar.setValue(quality);
        qualityBar.setLabelBehavior(LabelFormatter.LABEL_GONE);
        qualityBar.addOnChangeListener((bar,value,user)->{
            if(user){ quality=(int)value; requestPreview(280); }
        });
        LinearLayout ends=row(controls,0);
        label(ends,"Low",13,muted,0,0); label(ends,"High",13,muted,WRAP,0);
        LinearLayout result=row(controls,18);
        label(result,"Size",15,ink,0,0);
        size=label(result,"",20,accent,WRAP,0);
        action=add(page,button("Compress",v->act()),MATCH,dp(64),14);
        status=label(page,"",14,muted,WRAP,6);
        status.setGravity(Gravity.CENTER);
        layout();
    }

    // A stack of photo, sound and video tiles in the current system palette.
    final class Artwork extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path=new Path(), triangle=new Path();
        Artwork(){super(MainActivity.this);}
        protected void onDraw(Canvas c){
            c.translate(getWidth()/2f,getHeight()/2f); c.scale(dp(100)/100f,dp(100)/100f);
            for(int i=-1;i<=1;i++){
                c.save(); c.translate(i*55,3); c.rotate(i*16);
                p.setColor(i<0?onTint:accent); c.drawRoundRect(-44,-48,44,48,18,18,p);
                p.setColor(tint);
                if(i<0){p.setTextSize(46);c.drawText("♫",-24,14,p);}
                if(i>0){
                    p.setColor(color(attr.colorOnPrimary));
                    c.drawCircle(17,-16,7,p);
                    path.reset();path.moveTo(-18,19);path.lineTo(3,-6);path.lineTo(29,19);path.close();c.drawPath(path,p);
                }
                c.restore();
            }
            p.setColor(color(attr.colorSurface));c.drawRoundRect(-46,-54,46,54,21,21,p);
            p.setColor(accent);c.drawCircle(0,0,26,p);
            p.setColor(color(attr.colorOnPrimary));triangle.reset();
            triangle.moveTo(-7,-12);triangle.lineTo(13,0);triangle.lineTo(-7,12);triangle.close();c.drawPath(triangle,p);
        }
    }

    String bytes(long n){return android.text.format.Formatter.formatShortFileSize(this,n);}
    String stamp(long ms){return String.format(Locale.ROOT,"%d:%02d",ms/60000,ms/1000%60);}
    void updateTime(){
        time.setText(stamp(source.position)+" – "+stamp(Math.min(source.duration,source.position+Plan.CLIP))+"   /   "+stamp(source.duration));
    }
    void layout(){
        boolean loaded=source!=null, big=collapse.isEnabled();
        show(header,!big); show(welcome,!loaded); show(close,big);
        show(choose,loaded); show(name,loaded&&!big); show(details,loaded&&!big);
        show(preview,loaded); show(controls,loaded&&!big); show(action,loaded&&!big);
        show(timeline,big && !source.picture);
        if(!loaded)return;
        name.setText(source.name);
        details.setText((source.bytes>0?bytes(source.bytes)+"   ·   ":"")+
                (source.picture?"Image":stamp(source.duration))+"   →   "+source.suffix().toUpperCase(Locale.ROOT));
        ViewGroup.LayoutParams lp=preview.getLayoutParams();
        int screen=getResources().getConfiguration().screenHeightDp;
        lp.height=dp(big?Math.max(192,screen-(source.picture?150:292)):Math.min(300,Math.max(160,screen-500)));
        preview.setLayoutParams(lp);
        preview.setContentDescription(big?"Done":"Expand preview");
        if(big && !source.picture){
            scrub.setValue(0); scrub.setValueTo(Math.max(1,source.duration-Plan.CLIP));
            scrub.setValue(source.position); show(scrub,source.duration>Plan.CLIP);
            updateTime();
        }
    }
    @Override public void onConfigurationChanged(android.content.res.Configuration c){
        super.onConfigurationChanged(c); layout();
    }
    void open(Uri uri){
        reset(); source=null; layout();
        show(welcome,false); status.setText("Reading file…");
        int ticket=generation;
        work=worker.submit(()->{
            try {
                Source s=Source.open(this,uri);
                main.post(()->{
                    if(ticket!=generation)return;
                    source=s; layout(); requestPreview(0);
                });
            }catch(Exception e){main.post(()->{
                if(ticket==generation){ layout(); status.setText("Couldn’t read this file. Try another format."); }
            });}
        });
    }
    void reset(){
        generation++;
        main.removeCallbacksAndMessages(null);
        if(work!=null)work.cancel(true);
        stopPlayer();
        if(transformer!=null){transformer.cancel();transformer=null;}
        if(writing!=null)writing.delete();
        if(sample!=null)sample.delete();
        writing=sample=null; saved=null; ready=false;
        poster.setImageDrawable(null);
    }
    void requestPreview(long delay){
        reset();
        level.setText(LEVELS[quality]);
        size.setText(source.picture?"…":"~"+bytes(source.plan(quality).estimate));
        status.setText("");
        action.setEnabled(false); action.setText(source.picture?"Save image":"Compress & save");
        show(spinner,true); show(badge,false); show(playback,false);
        main.postDelayed(()->encode(true),delay);
    }
    void encode(boolean previewOnly){
        Source input=source; int q=quality, ticket=generation;
        File file=new File(getCacheDir(),"pebble-"+UUID.randomUUID()+"."+source.suffix());
        writing=file;
        if(input.picture){
            work=worker.submit(()->{
                try { input.jpeg(this,q,file); finishSample(ticket,input,file); }
                catch(Exception|OutOfMemoryError e){failed(ticket,file,e);}
            });
            return;
        }
        try {
            Plan p=input.plan(q);
            transformer=input.encoder(this,p,new Transformer.Listener(){
                public void onCompleted(Composition composition,ExportResult result){
                    if(ticket!=generation){file.delete();return;}
                    transformer=null;
                    if(previewOnly) work=worker.submit(()->finishSample(ticket,input,file));
                    else publish(file);
                }
                public void onError(Composition composition,ExportResult result,ExportException error){
                    failed(ticket,file,error);
                }
            });
            transformer.start(input.item(p,previewOnly),file.getAbsolutePath());
            if(!previewOnly) progress();
        }catch(Exception e){failed(ticket,file,e);}
    }
    void progress(){
        if(transformer==null || !exporting)return;
        ProgressHolder holder=new ProgressHolder();
        if(transformer.getProgress(holder)==Transformer.PROGRESS_STATE_AVAILABLE)
            status.setText("Compressing  "+holder.progress+"%");
        main.postDelayed(this::progress,350);
    }
    void finishSample(int ticket,Source input,File file){
        Bitmap image=null;
        try{
            if(input.picture){
                image=ImageDecoder.decodeBitmap(ImageDecoder.createSource(file),(decoder,info,src)->{
                    int edge=Math.max(info.getSize().getWidth(), info.getSize().getHeight());
                    decoder.setTargetSampleSize(Math.max(1,edge/1800));
                });
            }else if(input.film()){
                try(MediaMetadataRetriever r=new MediaMetadataRetriever()){
                    r.setDataSource(file.getPath());
                    image=r.getScaledFrameAtTime(Math.min(2500000,input.duration*500),
                            MediaMetadataRetriever.OPTION_CLOSEST,1080,1080);
                }
            }
        }catch(Exception ignored){}
        Bitmap frame=image;
        main.post(()->{
            if(ticket!=generation){file.delete();return;}
            sample=file; writing=null; ready=true;
            poster.setImageBitmap(frame);
            if(!input.picture && !input.film()) poster.setImageResource(R.drawable.sound);
            if(input.picture || input.duration<=Plan.CLIP) size.setText(bytes(file.length()));
            action.setEnabled(true);
            show(spinner,false);
            badge.setText(input.picture?"Expand":input.duration<Plan.CLIP?"▶  Preview":"▶  5s preview");
            show(badge,!collapse.isEnabled());
            if(collapse.isEnabled()&&!input.picture) play();
        });
    }
    void failed(int ticket,File file,Throwable e){
        android.util.Log.e("Pebble","Encoding failed",e);
        file.delete();
        main.post(()->{
            if(ticket!=generation)return;
            transformer=null; writing=null;
            show(spinner,false);
            if(exporting) unlock();
            status.setText("Couldn’t compress this file. Try another quality or format.");
            if(!source.picture) action.setEnabled(true);
        });
    }
    void act(){
        if(exporting){
            if(copying)return;
            generation++;
            if(transformer!=null)transformer.cancel();
            transformer=null;
            if(writing!=null)writing.delete();
            writing=null;
            unlock(); status.setText("Cancelled"); return;
        }
        if(saved!=null){
            Intent share=new Intent(Intent.ACTION_SEND).setType(getContentResolver().getType(saved))
                    .putExtra(Intent.EXTRA_STREAM,saved).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(share,null)); return;
        }
        exporting=true; choose.setEnabled(false); qualityBar.setEnabled(false);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        action.setText("Cancel"); status.setText("Compressing…");
        if(ready && (source.picture || source.duration<=Plan.CLIP)) publish(sample);
        else encode(false);
    }
    void publish(File file){
        copying=true; action.setEnabled(false); status.setText("Saving…");
        int ticket=generation; Source input=source;
        long count=file.length();
        work=worker.submit(()->{
            try{
                Uri uri=input.save(getContentResolver(),file);
                main.post(()->{
                    if(ticket!=generation)return;
                    saved=uri; unlock(); size.setText(bytes(count));
                    status.setText("Saved to Downloads/Pebble");
                    action.setText("Share");
                });
            }catch(Exception e){main.post(()->{
                if(ticket==generation){unlock(); status.setText("Couldn’t save. Check available storage.");}
            });}finally{if(file!=sample)file.delete();}
        });
    }
    void unlock(){
        writing=null; copying=exporting=false;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        choose.setEnabled(true); qualityBar.setEnabled(true); action.setEnabled(true);
        action.setText(source.picture?"Save image":"Compress & save");
    }

    void expand(boolean big){
        collapse.setEnabled(big); layout();
        show(badge,!big && ready);
        if(big && ready && !source.picture) play(); else stopPlayer();
    }
    void play(){
        stopPlayer();
        if(!getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))return;
        int session=playbackSession;
        try {
            if(source.film()){
                // A reused VideoView can reopen the previous clip when its surface returns.
                video=new VideoView(this);
                video.setOnPreparedListener(mp->{
                    if(session!=playbackSession)return;
                    player=mp;
                    begin();
                });
                video.setOnErrorListener((mp,a,b)->{playError(session);return true;});
                video.setVideoPath(sample.getPath());
                preview.addView(video,1,new FrameLayout.LayoutParams(MATCH,MATCH,Gravity.CENTER));
            }else{
                player=new MediaPlayer();
                player.setDataSource(sample.getPath());
                player.setOnPreparedListener(mp->{if(mp==player)begin();});
                player.setOnErrorListener((mp,a,b)->{playError(session);return true;});
                player.prepareAsync();
            }
        }catch(Exception e){playError(session);}
    }
    void begin(){
        try {
            player.setLooping(true); player.start(); playback.setText("Pause"); show(playback,true);
        }catch(IllegalStateException e){playError(playbackSession);}
    }
    void toggle(){
        if(player==null){play();return;}
        try {
            if(player.isPlaying()){player.pause();playback.setText("Play");}
            else begin();
        }catch(IllegalStateException e){playError(playbackSession);}
    }
    void playError(int session){
        if(session!=playbackSession)return;
        stopPlayer();
        playback.setText("Retry");
        show(playback,collapse.isEnabled() && ready);
    }
    void stopPlayer(){
        playbackSession++;
        if(video!=null){
            video.stopPlayback();
            preview.removeView(video);
            video=null;
        }else if(player!=null)player.release();
        player=null;show(playback,false);
    }
    @Override protected void onPause(){stopPlayer();super.onPause();}
    @Override protected void onResume(){
        super.onResume();
        if(ready && collapse.isEnabled() && !source.picture)play();
    }
    @Override protected void onDestroy(){
        reset(); worker.shutdownNow();super.onDestroy();
    }
}
