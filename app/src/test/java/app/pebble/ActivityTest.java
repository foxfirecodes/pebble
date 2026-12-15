package app.pebble;

import android.graphics.*;
import android.net.Uri;
import android.view.View;
import java.io.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34, qualifiers="w393dp-h850dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
public class ActivityTest {
    @Test public void playbackErrorsStayWithTheCurrentClip(){
        try(var controller=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=controller.get();
            a.source=new Source();
            a.source.name="sample.mp4";
            a.source.duration=20000;
            a.source.width=1080;
            a.expand(true);
            a.ready=true;
            a.status.setText("Saved to Downloads/Pebble");
            int previous=a.playbackSession;
            a.stopPlayer();
            a.playError(previous);
            assertEquals(View.GONE,a.playback.getVisibility());
            a.playError(a.playbackSession);
            assertEquals("Retry",a.playback.getText().toString());
            assertEquals(View.VISIBLE,a.playback.getVisibility());
            int closing=a.playbackSession;
            a.expand(false);
            a.playError(closing);
            assertEquals(View.GONE,a.playback.getVisibility());
            assertEquals("Saved to Downloads/Pebble",a.status.getText().toString());
            assertEquals(View.VISIBLE,a.badge.getVisibility());
        }
    }

    @Test public void pickPreviewAndExpand() throws Exception {
        try(var controller=Robolectric.buildActivity(MainActivity.class).setup()){
            MainActivity a=controller.get();
            assertEquals(View.VISIBLE,a.welcome.getVisibility());
            assertEquals(View.GONE,a.preview.getVisibility());
            assertEquals(4f,a.qualityBar.getValueTo(),0);
            assertEquals(1f,a.qualityBar.getStepSize(),0);
            File original=new File(a.getCacheDir(),"original.png");
            Bitmap b=Bitmap.createBitmap(1200,600,Bitmap.Config.ARGB_8888);
            b.eraseColor(Color.RED);
            try(OutputStream out=new FileOutputStream(original)){
                b.compress(Bitmap.CompressFormat.PNG,100,out);
            }
            Source s=new Source();
            s.name="photo.png"; s.picture=true; s.uri=Uri.fromFile(original);
            a.source=s;
            a.layout();
            File test=new File(a.getCacheDir(),"preview.jpg");
            s.jpeg(a,0,test);
            Bitmap jpeg=BitmapFactory.decodeFile(test.getPath());
            assertEquals(800,jpeg.getWidth());
            assertEquals(400,jpeg.getHeight());
            a.finishSample(a.generation,s,test);
            Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
            assertTrue(a.ready);
            a.preview.performClick();
            assertEquals(View.GONE,a.controls.getVisibility());
            a.close.performClick();
            assertEquals(View.VISIBLE,a.controls.getVisibility());
            s.picture=false;s.width=1080;s.height=1920;s.duration=60000;s.position=15000;
            a.ready=false;
            a.expand(true);
            assertEquals(55000f,a.scrub.getValueTo(),0);
            assertEquals(15000f,a.scrub.getValue(),0);
            Plan plan=s.plan(2);
            var clip=s.item(plan,true).mediaItem.clippingConfiguration;
            assertEquals(15000,clip.startPositionMs);
            assertEquals(20000,clip.endPositionMs);
            assertEquals(0,s.item(plan,false).mediaItem.clippingConfiguration.startPositionMs);
        }
    }
}
