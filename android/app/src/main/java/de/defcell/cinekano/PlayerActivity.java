package de.defcell.cinekano;

import android.app.*;
import android.os.*;
import android.content.res.Configuration;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.util.Rational;
import android.view.*;
import android.widget.*;
import androidx.media3.common.*;
import androidx.media3.datasource.*;
import androidx.media3.exoplayer.*;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;
import java.util.*;
import java.util.concurrent.*;
import de.defcell.cinekano.core.*;
import static de.defcell.cinekano.core.Models.*;

@androidx.annotation.OptIn(markerClass=androidx.media3.common.util.UnstableApi.class)
public final class PlayerActivity extends androidx.activity.ComponentActivity {
    private ExoPlayer player; private PlayerView view; private FrameLayout root, videoFrame; private ScrollView page; private LinearLayout compact; private TextView compactStatus; private ProgressBar busy;
    private final ExecutorService work=Executors.newFixedThreadPool(2);private final Handler main=new Handler(Looper.getMainLooper());
    private final Set<String> failedOffers=Collections.synchronizedSet(new HashSet<>());
    private CatalogSource source;private String sourceId;private EpisodeNavigator navigator;private Episode previousEpisode,nextEpisode;private Future<?> navigationTask;private int navigationGeneration;private TextView seriesHeading,episodeCaption; private boolean navigationFailed;
    private Future<?> pending;private volatile int generation;private SiteClient site;private PlaybackStore store;
    private String seriesTitle="";private String episodeUrl,title,poster,series,preferredProvider,preferredTrack,accountScope;private boolean en,tv,playing=true,renewed,seenAttempted;private boolean stopped,fullscreen,zoomToFill;private int compactOrientation;
    private long position,duration,watched,lastTick,lastSavedAt;private EpisodePage episode;private Provider active;
    private View playbackOverlay;private View commentsPanel;private StreamVerificationDialog verification;
    String tr(String de,String eng){return en?eng:de;}
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);Appearance.apply(this);site=((CinekanoApp)getApplication()).site;sourceId=Objects.toString(getIntent().getStringExtra("source"),"anime");try{source=((CinekanoApp)getApplication()).catalogs().source(sourceId);}catch(IllegalArgumentException e){finish();return;}navigator=new EpisodeNavigator(source);accountScope=sourceId.equals("anime")?((CinekanoApp)getApplication()).accountScopeSnapshot():"local_"+sourceId;store=new PlaybackStore(this,accountScope);tv="tv".equals(BuildConfig.FLAVOR);en="en".equals(getIntent().getStringExtra("language"));
        seriesTitle=getIntent().getStringExtra("seriesTitle");if(seriesTitle==null)seriesTitle="";episodeUrl=getIntent().getStringExtra("episode");title=Objects.toString(getIntent().getStringExtra("title"),"CINEKANO");poster=Objects.toString(getIntent().getStringExtra("poster"),"");series=Objects.toString(getIntent().getStringExtra("series"),"");preferredProvider="";preferredTrack=Objects.toString(getIntent().getStringExtra("track"),"de");
        zoomToFill=saved!=null?saved.getBoolean("zoomToFill",false):getSharedPreferences("preferences",MODE_PRIVATE).getBoolean("playerZoomToFill",false);
        if(saved!=null){episodeUrl=saved.getString("episodeUrl",episodeUrl);title=saved.getString("episodeTitle",title);}
        if(source.url(episodeUrl).isBlank()){finish();return;}compactOrientation=saved==null?getRequestedOrientation():saved.getInt("compactOrientation",android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);fullscreen=tv||(saved!=null&&saved.getBoolean("fullscreen"));
        if(saved!=null){position=saved.getLong("position");playing=saved.getBoolean("playing",true);watched=saved.getLong("watched");preferredProvider=saved.getString("provider",preferredProvider);preferredTrack=saved.getString("track",preferredTrack);seenAttempted=saved.getBoolean("seen");}
        else{PlaybackStore.Entry old=store.get(episodeUrl,preferredTrack);if(old!=null&&(old.duration()<=0||old.position()<old.duration()-20000))position=old.position();}
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        root=new FrameLayout(this);root.setBackgroundColor(Color.BLACK);setContentView(root);
        page=new ScrollView(this);page.setFillViewport(true);page.setVerticalScrollBarEnabled(false);compact=new LinearLayout(this);compact.setOrientation(LinearLayout.VERTICAL);compact.setPadding(0,0,0,dp(32));page.addView(compact);root.addView(page,new FrameLayout.LayoutParams(-1,-1));
        videoFrame=new FrameLayout(this);videoFrame.setBackgroundColor(Color.BLACK);compact.addView(videoFrame);
        String customHeading=tv?CustomTitles.get(this,series.isBlank()?episodeUrl:series):"";
        seriesHeading=text(customHeading.isBlank()?(seriesTitle.isBlank()?title:seriesTitle):customHeading,25);seriesHeading.setTypeface(seriesHeading.getTypeface(),android.graphics.Typeface.BOLD);seriesHeading.setPadding(dp(16),dp(20),dp(16),0);seriesHeading.setContentDescription(tr("Zur Serienübersicht","Open title details"));seriesHeading.setFocusable(true);seriesHeading.setOnClickListener(v->openTitle());compact.addView(seriesHeading);
        view=new PlayerView(this);view.setBackgroundColor(Color.BLACK);view.setResizeMode(androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT);view.setKeepContentOnPlayerReset(true);View settings=view.findViewById(androidx.media3.ui.R.id.exo_settings);if(settings!=null)settings.setVisibility(View.GONE);View timeBar=view.findViewById(androidx.media3.ui.R.id.exo_progress);if(timeBar instanceof androidx.media3.ui.DefaultTimeBar){((androidx.media3.ui.DefaultTimeBar)timeBar).setPlayedColor(MainActivity.ACCENT);((androidx.media3.ui.DefaultTimeBar)timeBar).setScrubberColor(MainActivity.PURPLE);}view.setControllerShowTimeoutMs(3000);videoFrame.addView(view,new FrameLayout.LayoutParams(-1,-1));
        TextView caption=text(title,tv?27:23);episodeCaption=caption;caption.setVisibility(title.equals(seriesHeading.getText().toString())?View.GONE:View.VISIBLE);caption.setTypeface(caption.getTypeface(),android.graphics.Typeface.BOLD);caption.setPadding(dp(16),dp(8),dp(16),dp(10));compact.addView(caption);
        compactStatus=text(tr("Video wird vorbereitet …","Preparing video …"),13);compactStatus.setPadding(dp(16),dp(8),dp(16),0);compactStatus.setTextColor(MainActivity.MUTED);compact.addView(compactStatus);
        busy=new ProgressBar(this);busy.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(tv?MainActivity.ACCENT:PhoneBrand.read(this).accent));videoFrame.addView(busy,new FrameLayout.LayoutParams(dp(38),dp(38),Gravity.CENTER));
        view.setUseController(false);
        playbackOverlay=JellyPlayerOverlay.create(this,en);
        videoFrame.addView(playbackOverlay,1,new FrameLayout.LayoutParams(-1,-1));
        root.setOnApplyWindowInsetsListener((v,insets)->{if(Build.VERSION.SDK_INT>=30){android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());boolean fill=fullscreen||isInPictureInPictureMode();v.setPadding(fill?0:bars.left,fill?0:bars.top,fill?0:bars.right,fill?0:bars.bottom);}else v.setFitsSystemWindows(!fullscreen);layoutVideo(fullscreen||isInPictureInPictureMode());return insets;});
        root.addOnLayoutChangeListener((v,l,t,rr,bb,ol,ot,orr,obb)->{if(rr-l!=orr-ol||bb-t!=obb-ot)layoutVideo(fullscreen||isInPictureInPictureMode());});
        getOnBackPressedDispatcher().addCallback(this,new androidx.activity.OnBackPressedCallback(true){@Override public void handleOnBackPressed(){goBack();}});
        layoutVideo(fullscreen);applyWindowMode();if(fullscreen&&!tv)setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);view.requestFocus();
    }
    private void setStatus(String value){compactStatus.setText(value);}
    void goBack(){if(fullscreen&&!tv&&!isInPictureInPictureMode())setFullscreen(false);else finish();}
    private void setFullscreen(boolean value){
        if(fullscreen==value)return;fullscreen=value;layoutVideo(value);applyWindowMode();
        if(!tv)setRequestedOrientation(value?android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE:compactOrientation);
        view.showController();updatePip();
    }
    private void layoutVideo(boolean fill){
        if(videoFrame==null)return;android.view.ViewGroup target=fill?root:compact;
        if(videoFrame.getParent()!=target){((android.view.ViewGroup)videoFrame.getParent()).removeView(videoFrame);if(fill)root.addView(videoFrame);else compact.addView(videoFrame,0);}
        page.setVisibility(fill?View.GONE:View.VISIBLE);
        if(fill)videoFrame.setLayoutParams(new FrameLayout.LayoutParams(-1,-1));
        else{int available=Math.max(1,(root.getWidth()>0?root.getWidth():getResources().getDisplayMetrics().widthPixels)-root.getPaddingLeft()-root.getPaddingRight()-compact.getPaddingLeft()-compact.getPaddingRight());int height=root.getHeight()>0?root.getHeight():getResources().getDisplayMetrics().heightPixels;int width=Math.min(available,(int)(Math.max(dp(160),height*(tv?.65f:.55f))*16/9));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(width,Math.round(width*9f/16));lp.gravity=Gravity.CENTER_HORIZONTAL;videoFrame.setLayoutParams(lp);}
        view.setResizeMode(fullscreen&&zoomToFill&&!isInPictureInPictureMode()?androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM:androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT);
    }

    ExoPlayer engine(){return player;}
    boolean hasPrevious(){return previousEpisode!=null;}
    boolean hasNext(){return nextEpisode!=null;}
    boolean retryNavigation(){return navigationFailed;}
    boolean expanded(){return fullscreen;}
    boolean cropped(){return zoomToFill;}
    String currentTitle(){
        if (!tv) return title;
        String custom = CustomTitles.get(this, series.isBlank() ? episodeUrl : series);
        if (custom.isBlank()) custom = seriesTitle;
        if (custom.isBlank()) return title;
        return sourceId.equals("movies") || title.isBlank() || custom.equals(title)
            ? custom : custom + " · " + title;
    }
    void previous(){changeEpisode(previousEpisode);}
    void next(){if(navigationFailed)loadNavigation();else changeEpisode(nextEpisode);}
    void expand(){setFullscreen(!fullscreen);}
    void toggleResize(){
        zoomToFill=!zoomToFill;
        getSharedPreferences("preferences",MODE_PRIVATE).edit().putBoolean("playerZoomToFill",zoomToFill).apply();
        layoutVideo(fullscreen);
    }
    private TextView text(String value,int sp){TextView t=new TextView(this);t.setText(value);t.setTextColor(tv?Color.WHITE:PhoneBrand.read(this).text);t.setTextSize(sp);t.setTypeface(android.graphics.Typeface.DEFAULT);return t;}
    @Override protected void onStart(){super.onStart();stopped=false;if(view!=null&&!isFinishing()&&player==null){loadOffers(false);loadNavigation();}}
    private void loadOffers(boolean refresh){
        int request=++generation;if(pending!=null)pending.cancel(true);busy.setVisibility(View.VISIBLE);setStatus(tr("Video wird geladen …","Loading video …"));
        pending=work.submit(()->{try{
            EpisodePage page=source.episode(episodeUrl);if(Thread.currentThread().isInterrupted()||request!=generation)return;
            Provider selected=page.providers().stream().filter(p->p.trackKey().equals(preferredTrack)&&!failedOffers.contains(p.url()+"#"+p.trackKey())).findFirst().orElseGet(()->page.providers().stream().filter(p->!failedOffers.contains(p.url()+"#"+p.trackKey())).findFirst().orElse(null));
            if(selected==null)throw new java.io.IOException(tr("Dieses Video ist gerade nicht verfügbar.","This video is currently unavailable."));
            // A refreshed missing track must not silently change the audio/subtitle language.
            if(refresh&&!selected.trackKey().equals(preferredTrack))throw new java.io.IOException(tr("Die gewählte Sprache ist gerade nicht verfügbar.","Your selected language is currently unavailable."));
            main.post(()->{if(valid(request)){episode=page;if(commentsPanel!=null)compact.removeView(commentsPanel);commentsPanel=null;if(sourceId.equals("anime")){commentsPanel=JellyPlayerOverlay.comments(this,page.seriesId(),page.episodeId(),en,()->startActivity(new android.content.Intent(this,MainActivity.class).putExtra("showAccount",true)));compact.addView(commentsPanel);}resolve(selected,false);}});
        }catch(Exception e){main.post(()->{if(valid(request))failure(sourceMessage(e.getMessage()));});}});
    }
    private void resolve(Provider offer,boolean userChoice){resolve(offer,userChoice,false);}
    private void resolve(Provider offer,boolean userChoice,boolean verified){
        if(verification!=null){verification.close();verification=null;}
        if(userChoice)renewed=false;
        if(player!=null){position=player.getCurrentPosition();playing=player.getPlayWhenReady();duration=player.getDuration()>0?player.getDuration():duration;save();player.pause();}
        int request=++generation;if(pending!=null)pending.cancel(true);busy.setVisibility(View.VISIBLE);setStatus(tr("Video wird vorbereitet …","Preparing video …"));
        pending=work.submit(()->{try{Media media=verified?new StreamResolver(new HttpTransport(),new java.net.CookieManager(null,java.net.CookiePolicy.ACCEPT_ORIGINAL_SERVER),Set.of(),java.net.URI.create(episodeUrl).resolve("/").toString()).resolve(offer):source.resolve(offer);main.post(()->{if(valid(request)){active=offer;preferredProvider=offer.name();preferredTrack=offer.trackKey();attach(media);}});}catch(Exception e){main.post(()->{if(valid(request)){if(e instanceof StreamResolver.VerificationRequiredException)verifyOffer(offer,request);else tryNext(offer);}});}});
    }
    private void verifyOffer(Provider offer,int request){
        busy.setVisibility(View.GONE);setStatus(tr("Bestätigung erforderlich","Verification required"));
        if(verification!=null)return;
        try{verification=new StreamVerificationDialog(this,episodeUrl,offer,u->!source.url(u).isBlank(),en,result->{
            verification=null;if(!valid(request))return;
            source.acceptBrowserSession(result.sourceOrigin(),result.cookies());
            failedOffers.add(offer.url()+"#"+offer.trackKey());
            resolve(new Provider(offer.name(),offer.language(),result.providerUrl(),offer.trackKey(),offer.linkId()),false,true);
        },()->{verification=null;if(valid(request))setStatus(tr("Bestätigung abgebrochen","Verification cancelled"));},()->{verification=null;if(valid(request))failure(tr("Die Bestätigung konnte nicht geladen werden. Versuche es erneut.","Verification could not load. Please try again."));});}
        catch(RuntimeException e){verification=null;failure(tr("Die Bestätigung konnte nicht geöffnet werden. Prüfe, ob Android System WebView verfügbar und aktuell ist.","Verification could not open. Check that Android System WebView is available and up to date."));}
    }
    private void tryNext(Provider failed){failedOffers.add(failed.url()+"#"+failed.trackKey());renewed=false;Provider next=episode==null?null:episode.providers().stream().filter(p->p.trackKey().equals(preferredTrack)&&!failedOffers.contains(p.url()+"#"+p.trackKey())).findFirst().orElse(null);if(next!=null)resolve(next,false);else failure(tr("Das Video konnte gerade nicht gestartet werden. Versuche es später erneut oder wähle eine andere Sprache.","The video could not start. Try again later or choose another language."));}
    private boolean valid(int request){return !isFinishing()&&!isDestroyed()&&!stopped&&request==generation;}
    private void attach(Media media){
        if(player!=null){view.setPlayer(null);player.release();}
        DefaultHttpDataSource.Factory http=new DefaultHttpDataSource.Factory().setUserAgent(HttpTransport.USER_AGENT).setAllowCrossProtocolRedirects(false).setConnectTimeoutMs(15000).setReadTimeoutMs(20000);
        if(!media.referer().isBlank())http.setDefaultRequestProperties(Map.of("Referer",media.referer()));
        player=new ExoPlayer.Builder(this,new DefaultRenderersFactory(this).setEnableDecoderFallback(true)).setMediaSourceFactory(new DefaultMediaSourceFactory(http)).build();
        player.setAudioAttributes(new androidx.media3.common.AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),true);player.setHandleAudioBecomingNoisy(true);
        view.setPlayer(player);setStatus(Languages.label(active.trackKey(),active.language(),en));
        player.addListener(new Player.Listener(){
            @Override public void onPlaybackStateChanged(int state){busy.setVisibility(state==Player.STATE_BUFFERING?View.VISIBLE:View.GONE);if(state==Player.STATE_READY){duration=player.getDuration()>0?player.getDuration():0;}updatePip();}
            @Override public void onIsPlayingChanged(boolean value){lastTick=SystemClock.elapsedRealtime();updatePip();if(value)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);}
            @Override public void onPlayerError(PlaybackException error){
                int code=0;Throwable cause=error;while(cause!=null){if(cause instanceof HttpDataSource.InvalidResponseCodeException)code=((HttpDataSource.InvalidResponseCodeException)cause).responseCode;cause=cause.getCause();}
                if((code==403||code==410)&&!renewed){renewed=true;save();loadOffers(true);return;}
                if(active!=null)tryNext(active);else failure(tr("Video nicht verfügbar.","Video unavailable."));
            }
        });
        MediaItem.Builder item=new MediaItem.Builder().setUri(media.url()).setMediaMetadata(new MediaMetadata.Builder().setTitle(title).build());if(!media.mimeType().isBlank())item.setMimeType(media.mimeType());
        player.setMediaItem(item.build(),Math.max(0,position));player.prepare();player.setPlayWhenReady(playing);view.showController();lastTick=SystemClock.elapsedRealtime();main.removeCallbacks(tick);main.postDelayed(tick,1000);
    }
    private final Runnable tick=new Runnable(){@Override public void run(){
        if(player==null||stopped)return;long now=SystemClock.elapsedRealtime();if(player.isPlaying())watched+=Math.max(0,Math.min(2000,now-lastTick));lastTick=now;position=player.getCurrentPosition();if(player.getDuration()>0)duration=player.getDuration();
        if(sourceId.equals("anime")&&!seenAttempted&&watched>=120000&&site.signedIn()&&accountScope.equals(site.accountScope())&&episode!=null&&episode.episodeId()>0){seenAttempted=true;EpisodePage p=episode;work.execute(()->{try{site.markSeen(p,accountScope);}catch(Exception e){main.post(()->{if(!isFinishing()&&compactStatus!=null)setStatus(tr("Gesehen-Status nicht synchronisiert","Watched status was not synced"));});}});}
        if(now-lastSavedAt>=10000){save();lastSavedAt=now;}main.postDelayed(this,1000);
    }};
    final TrackPicker trackPicker=new TrackPicker();
    void chooseSource(){
        if(episode==null||episode.providers().isEmpty()){failedOffers.clear();loadOffers(true);return;}
        LinkedHashMap<String,String> languages=new LinkedHashMap<>();for(Provider p:episode.providers())languages.putIfAbsent(p.trackKey(),Languages.label(p.trackKey(),p.language(),en));List<String> keys=new ArrayList<>(languages.keySet());String[] labels=languages.values().toArray(new String[0]);
        EpisodePage pickerEpisode=episode;trackPicker.show(true,Arrays.asList(labels),keys.indexOf(preferredTrack),which->{if(episode!=pickerEpisode)return;preferredTrack=keys.get(which);getSharedPreferences("preferences",MODE_PRIVATE).edit().putString("track",preferredTrack).apply();failedOffers.clear();Provider next=episode.providers().stream().filter(p->p.trackKey().equals(preferredTrack)).findFirst().orElseThrow();resolve(next,true);});
    }
    void chooseQuality(){
        if(player==null)return;List<String> labels=new ArrayList<>();List<TrackSelectionOverride> choices=new ArrayList<>();labels.add(tr("Automatisch","Auto"));choices.add(null);
        Map<Integer,TrackSelectionOverride> resolutions=qualityOptions(player.getCurrentTracks());
        for(var item:resolutions.entrySet()){labels.add(item.getKey()+"p");choices.add(item.getValue());}
        ExoPlayer pickerPlayer=player;
        int selected=0;
        for(int i=1;i<choices.size();i++)if(player.getTrackSelectionParameters().overrides.containsValue(choices.get(i)))selected=i;
        trackPicker.show(false,labels,selected,which->{if(player==null||player!=pickerPlayer)return;TrackSelectionParameters.Builder builder=player.getTrackSelectionParameters().buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO);if(choices.get(which)!=null)builder.setOverrideForType(choices.get(which));player.setTrackSelectionParameters(builder.build());});
    }
    static Map<Integer,TrackSelectionOverride> qualityOptions(Tracks tracks){
        java.util.TreeMap<Integer,TrackSelectionOverride> resolutions=new java.util.TreeMap<>(java.util.Comparator.reverseOrder());Map<Integer,Integer> rates=new HashMap<>();
        for(Tracks.Group group:tracks.getGroups())if(group.getType()==C.TRACK_TYPE_VIDEO)for(int i=0;i<group.length;i++)if(group.isTrackSupported(i)){Format f=group.getTrackFormat(i);if(f.height>0&&(!rates.containsKey(f.height)||f.bitrate>rates.get(f.height))){rates.put(f.height,f.bitrate);resolutions.put(f.height,new TrackSelectionOverride(group.getMediaTrackGroup(),List.of(i)));}}
        return resolutions;
    }
    private String sourceMessage(String message){return tr("Das Video ist gerade nicht verfügbar. Bitte später erneut versuchen.","The video is currently unavailable. Please try again later.");}
    private void failure(String message){
        busy.setVisibility(View.GONE);setStatus(tr("Video nicht verfügbar","Video unavailable"));
        if(isInPictureInPictureMode())return;
        Dialogs.builder(this).setTitle(tr("Kurzer Zwischenstopp","A quick pause")).setMessage(message==null?tr("Das Video konnte nicht geladen werden.","The video could not load."):message).setPositiveButton(tr("Sprache wählen","Choose language"),(d,w)->chooseSource()).setNeutralButton(tr("Erneut versuchen","Try again"),(d,w)->{failedOffers.clear();loadOffers(true);}).setNegativeButton(tr("Zurück","Back"),(d,w)->finish()).show();
    }
    boolean pipAvailable(){return android.os.Build.VERSION.SDK_INT>=26&&!tv&&getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE);}
    private void updatePip(){if(Build.VERSION.SDK_INT<26||!pipAvailable())return;try{PictureInPictureParams.Builder b=new PictureInPictureParams.Builder().setAspectRatio(new Rational(16,9));if(Build.VERSION.SDK_INT>=31)b.setAutoEnterEnabled(player!=null&&player.isPlaying()).setSeamlessResizeEnabled(true);Rect rect=new Rect();view.getGlobalVisibleRect(rect);if(!rect.isEmpty())b.setSourceRectHint(rect);setPictureInPictureParams(b.build());}catch(IllegalArgumentException ignored){}}
    void enterPip(){if(Build.VERSION.SDK_INT>=26&&pipAvailable()&&player!=null){updatePip();try{enterPictureInPictureMode(new PictureInPictureParams.Builder().setAspectRatio(new Rational(16,9)).build());}catch(IllegalStateException|IllegalArgumentException e){Toast.makeText(this,tr("Bild-in-Bild ist auf diesem Gerät nicht erlaubt.","Picture in picture is not allowed on this device."),Toast.LENGTH_SHORT).show();}}}
    @Override public void onPictureInPictureModeChanged(boolean pip,Configuration configuration){super.onPictureInPictureModeChanged(pip,configuration);view.setUseController(false);if(playbackOverlay!=null)playbackOverlay.setVisibility(pip?View.GONE:View.VISIBLE);layoutVideo(pip||fullscreen);applyWindowMode();}
    private void applyWindowMode(){
        boolean fill=fullscreen||isInPictureInPictureMode();getWindow().setStatusBarColor(Color.BLACK);getWindow().setNavigationBarColor(Color.BLACK);
        if(Build.VERSION.SDK_INT>=30){getWindow().setDecorFitsSystemWindows(false);WindowInsetsController c=getWindow().getDecorView().getWindowInsetsController();if(c!=null){if(fill)c.hide(WindowInsets.Type.systemBars());else c.show(WindowInsets.Type.systemBars());c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);}}
        else getWindow().getDecorView().setSystemUiVisibility(fill?5894:0);
        if(Build.VERSION.SDK_INT>=28){WindowManager.LayoutParams attributes=getWindow().getAttributes();attributes.layoutInDisplayCutoutMode=fill?WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES:WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT;getWindow().setAttributes(attributes);}if(root!=null)root.requestApplyInsets();
    }
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused&&root!=null)applyWindowMode();}
    @Override public void onConfigurationChanged(Configuration configuration){super.onConfigurationChanged(configuration);layoutVideo(fullscreen||isInPictureInPictureMode());applyWindowMode();updatePip();}
    @Override public boolean onKeyDown(int key,KeyEvent event){if(key==KeyEvent.KEYCODE_MEDIA_NEXT){changeEpisode(nextEpisode);return true;}if(key==KeyEvent.KEYCODE_MEDIA_PREVIOUS){changeEpisode(previousEpisode);return true;}if(key==KeyEvent.KEYCODE_MENU){chooseSource();return true;}return super.onKeyDown(key,event);}
    private void save(){if(player!=null){position=player.getCurrentPosition();if(player.getDuration()>0)duration=player.getDuration();}if(store!=null&&active!=null)store.save(new PlaybackStore.Entry(episodeUrl,title,poster,series,active.trackKey(),active.name(),position,duration,System.currentTimeMillis(),seriesTitle));}
    @Override protected void onStop(){stopped=true;if(verification!=null){verification.close();verification=null;}generation++;navigationGeneration++;if(navigationTask!=null)navigationTask.cancel(true);if(pending!=null)pending.cancel(true);main.removeCallbacks(tick);if(player!=null){playing=player.getPlayWhenReady();save();view.setPlayer(null);player.release();player=null;}super.onStop();}
    @Override protected void onSaveInstanceState(Bundle state){save();state.putString("episodeUrl",episodeUrl);state.putString("episodeTitle",title);state.putLong("position",position);state.putBoolean("playing",player==null?playing:player.getPlayWhenReady());state.putLong("watched",watched);state.putString("provider",preferredProvider);state.putString("track",preferredTrack);state.putBoolean("seen",seenAttempted);state.putBoolean("fullscreen",fullscreen);state.putBoolean("zoomToFill",zoomToFill);state.putInt("compactOrientation",compactOrientation);super.onSaveInstanceState(state);}
    @Override protected void onDestroy(){generation++;work.shutdownNow();main.removeCallbacksAndMessages(null);super.onDestroy();}
    void openTitle(){save();setResult(RESULT_OK,new android.content.Intent().putExtra("openSeries",series.isBlank()?ContentIds.rootUrl(episodeUrl):series).putExtra("source",sourceId));finish();}
    private void loadNavigation(){
        int request=++navigationGeneration;String current=episodeUrl;navigationFailed=false;previousEpisode=null;nextEpisode=null;if(navigationTask!=null)navigationTask.cancel(true);
        navigationTask=work.submit(()->{try{EpisodeNavigator.Neighbours n=navigator.around(current);main.post(()->{if(!stopped&&!isDestroyed()&&request==navigationGeneration){previousEpisode=n.previous();nextEpisode=n.next();}});}catch(Exception e){main.post(()->{if(!stopped&&request==navigationGeneration)navigationFailed=true;});}});
    }
    private void changeEpisode(Episode target){
        if(target==null||!target.available()||source.url(target.url()).isBlank())return;
        save();generation++;if(pending!=null)pending.cancel(true);main.removeCallbacks(tick);if(player!=null){view.setPlayer(null);player.release();player=null;}
        episodeUrl=target.url();title=target.title();position=0;duration=0;watched=0;seenAttempted=false;renewed=false;playing=true;active=null;episode=null;failedOffers.clear();
        PlaybackStore.Entry old=store.get(episodeUrl,preferredTrack);if(old!=null&&(old.duration()<=0||old.position()<old.duration()-20000))position=old.position();store.selectSeason(series,episodeUrl);
        episodeCaption.setText(title);episodeCaption.setVisibility(View.VISIBLE);getIntent().putExtra("episode",episodeUrl).putExtra("title",title);loadOffers(false);loadNavigation();
    }
    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
}
