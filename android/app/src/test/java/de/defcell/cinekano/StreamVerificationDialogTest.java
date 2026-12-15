package de.defcell.cinekano;
import android.app.Activity;
import android.app.AlertDialog;
import android.webkit.WebView;
import java.lang.reflect.Field;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.shadow.api.Shadow;
import org.robolectric.shadows.*;
import de.defcell.cinekano.core.Models.Provider;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,application=CinekanoApp.class,shadows=StreamVerificationDialogTest.Workers.class)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
@LooperMode(LooperMode.Mode.PAUSED)
public class StreamVerificationDialogTest {
 @org.robolectric.annotation.Implements(android.webkit.ServiceWorkerController.class)
 public static class Workers {
  @org.robolectric.annotation.Implementation protected static android.webkit.ServiceWorkerController getInstance(){return new android.webkit.ServiceWorkerController(){
   private final android.webkit.ServiceWorkerWebSettings settings=new android.webkit.ServiceWorkerWebSettings(){private boolean blocked;private int mode;private boolean content,file;
    public void setCacheMode(int v){mode=v;}public int getCacheMode(){return mode;}public void setAllowContentAccess(boolean v){content=v;}public boolean getAllowContentAccess(){return content;}public void setAllowFileAccess(boolean v){file=v;}public boolean getAllowFileAccess(){return file;}public void setBlockNetworkLoads(boolean v){blocked=v;}public boolean getBlockNetworkLoads(){return blocked;}
   };
   public android.webkit.ServiceWorkerWebSettings getServiceWorkerWebSettings(){return settings;}public void setServiceWorkerClient(android.webkit.ServiceWorkerClient client){}
  };}
 }
 private static Object field(Object o,String n)throws Exception{Field f=o.getClass().getDeclaredField(n);f.setAccessible(true);return f.get(o);}
 @Test public void usesAnInternalRestrictedWindowAndNeverStartsAnExternalBrowser()throws Exception{
  var controller=Robolectric.buildActivity(Activity.class).setup().visible();Activity activity=controller.get();
  StreamVerificationDialog window=new StreamVerificationDialog(activity,"https://catalog.example/serie/demo/staffel-1/episode-1",new Provider("VOE","Deutsch","https://catalog.example/r?t=synthetic","de","1"),u->u.startsWith("https://catalog.example/"),false,result->fail("Unexpected automatic verification"),()->{},()->fail("Unexpected loading error"));
  try{
   WebView web=(WebView)field(window,"browser");assertTrue(web.getSettings().getJavaScriptEnabled());assertFalse(web.getSettings().getAllowFileAccess());assertFalse(web.getSettings().getAllowContentAccess());assertFalse(web.getSettings().getJavaScriptCanOpenWindowsAutomatically());
   assertNull(((ShadowActivity)Shadow.extract(activity)).getNextStartedActivity());assertTrue(((AlertDialog)field(window,"dialog")).isShowing());assertEquals(0f,((AlertDialog)field(window,"dialog")).getWindow().getAttributes().alpha,0f);
  }finally{window.close();assertFalse(((AlertDialog)field(window,"dialog")).isShowing());controller.pause().stop().destroy();}
 }
 @Test public void rejectsUnsafeOrUnrelatedTargets(){
  assertTrue(StreamVerificationDialog.providerEmbed("https://provider.example/e/video123"));
  assertFalse(StreamVerificationDialog.providerEmbed("http://provider.example/e/video123"));assertFalse(StreamVerificationDialog.providerEmbed("https://127.0.0.1/e/video123"));assertFalse(StreamVerificationDialog.providerEmbed("https://user@provider.example/e/video123"));assertFalse(StreamVerificationDialog.providerEmbed("https://provider.example/tracking"));
 }
}
