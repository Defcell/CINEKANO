package de.defcell.cinekano;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import android.content.Context;
import de.defcell.cinekano.core.SiteParser;
import de.defcell.cinekano.core.Models.*;
import java.util.*;
import javax.crypto.spec.SecretKeySpec;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,application=CinekanoApp.class)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class LocalFeaturesTest {
    @Test public void guestWatchlistAndFollowsAreSeparateFromAccountLists(){Context c=RuntimeEnvironment.getApplication();Anime a=new Anime(SiteParser.BASE+"/anime/example","Example","","","","");Library guest=new Library(c,"guest"),follow=new Library(c,"guest",true);guest.set(a,true);follow.set(a,true);assertTrue(guest.contains(a.url()));assertTrue(follow.contains(a.url()));assertFalse(new Library(c,"account").contains(a.url()));assertFalse(new Library(c,"account",true).contains(a.url()));guest.set(a,false);assertFalse(guest.contains(a.url()));assertTrue(follow.contains(a.url()));}
    @Test public void progressAndSeasonSurviveHistoryTrimmingAndNewStore(){Context c=RuntimeEnvironment.getApplication();PlaybackStore store=new PlaybackStore(c,"guest");String first=SiteParser.BASE+"/anime/first/staffel-2/episode-5";store.save(new PlaybackStore.Entry(first,"Episode 5","",SiteParser.BASE+"/anime/first","de","",95000,100000,1));for(int i=0;i<45;i++){String url=SiteParser.BASE+"/anime/other"+i+"/staffel-1/episode-1";store.save(new PlaybackStore.Entry(url,"Other","",SiteParser.seriesKey(url),"de","",1000,100000,i));}PlaybackStore next=new PlaybackStore(c,"guest");assertTrue(next.seen(first));assertTrue(next.started(first));assertEquals(first,next.last(SiteParser.seriesKey(first)).episode());assertEquals(95000,next.get(first,"de").position());assertEquals(SiteParser.BASE+"/anime/first/staffel-2",next.selectedSeason(SiteParser.seriesKey(first)));assertFalse(new PlaybackStore(c,"account").started(first));}
    @Test public void continueWatchingKeepsOnlyTheNewestEpisodePerSeriesAndSeparatesMedia(){
        Context c=RuntimeEnvironment.getApplication();PlaybackStore store=new PlaybackStore(c,"guest");String root=SiteParser.BASE+"/anime/recent";
        store.save(new PlaybackStore.Entry(root+"/staffel-1/episode-1","Episode 1","cover",root,"de","",5000,100000,1,"Recent anime"));
        store.save(new PlaybackStore.Entry(root+"/staffel-1/episode-2","Episode 2","cover",root+"/staffel-1","de","",7000,100000,2,"Recent anime"));
        assertEquals(1,new PlaybackStore(c,"guest").latestBySeries().size());assertEquals(root+"/staffel-1/episode-2",store.latestBySeries().get(0).episode());assertEquals("Recent anime",store.latestBySeries().get(0).seriesTitle());
        assertTrue(new PlaybackStore(c,"local_movies").latestBySeries().isEmpty());assertTrue(new PlaybackStore(c,"local_series").latestBySeries().isEmpty());assertTrue(new PlaybackStore(c,"account").latestBySeries().isEmpty());
    }
    @Test public void inboxBaselinesExistingEpisodesThenNotifiesOncePerNewEpisode(){Context c=RuntimeEnvironment.getApplication();SubscriptionFeed feed=new SubscriptionFeed(c,"guest");String root=SiteParser.BASE+"/anime/example",today=java.time.LocalDate.now().toString();Anime a=new Anime(root,"Example","","","","");CalendarEpisode old=new CalendarEpisode(today,"12:00","Example",root+"/staffel-1/episode-1","","de",true),fresh=new CalendarEpisode(today,"12:00","Example",root+"/staffel-1/episode-2","","de",true);feed.scan(List.of(a),Map.of(today,List.of(old)));assertEquals(0,feed.unread());feed.scan(List.of(a),Map.of(today,List.of(old,fresh,fresh)));assertEquals(1,feed.unread());feed.read();feed.scan(List.of(a),Map.of(today,List.of(old,fresh)));assertEquals(0,feed.unread());assertEquals(1,feed.notices().size());}
    @Test public void sessionCipherRejectsModifiedDataAndOtherAppIdentity()throws Exception{SecretKeySpec key=new SecretKeySpec(new byte[32],"AES");String sample="synthetic-session-only";byte[] sealed=SessionStore.encrypt(key,sample,"example.app");assertEquals(sample,SessionStore.decrypt(key,sealed,"example.app"));assertFalse(new String(sealed,java.nio.charset.StandardCharsets.UTF_8).contains(sample));try{SessionStore.decrypt(key,sealed,"other.app");fail();}catch(java.security.GeneralSecurityException expected){}sealed[sealed.length-1]^=1;try{SessionStore.decrypt(key,sealed,"example.app");fail();}catch(java.security.GeneralSecurityException expected){}}
    @Test public void languageLabelsIdentifyAudioAndSubtitleLanguages(){assertTrue(Languages.label("ja+de","",false).contains("🇯🇵 🇩🇪"));assertTrue(Languages.label("en","",true).contains("English · Dub"));assertTrue(Languages.label("ja+en","",true).contains("English subs"));}
    @Test public void qualityMenuDeduplicatesResolutionAcrossCodecGroups(){
        var hd=new androidx.media3.common.Format.Builder().setSampleMimeType("video/avc").setHeight(1080).setWidth(1920).setAverageBitrate(3000000).build();var sd=new androidx.media3.common.Format.Builder().setSampleMimeType("video/avc").setHeight(720).setWidth(1280).setAverageBitrate(1000000).build();var better=new androidx.media3.common.Format.Builder().setSampleMimeType("video/avc").setHeight(1080).setWidth(1920).setAverageBitrate(5000000).build();
        var first=new androidx.media3.common.Tracks.Group(new androidx.media3.common.TrackGroup("a",hd,sd),false,new int[]{4,4},new boolean[]{true,false});var second=new androidx.media3.common.Tracks.Group(new androidx.media3.common.TrackGroup("b",better,sd),false,new int[]{4,4},new boolean[]{false,false});var options=PlayerActivity.qualityOptions(new androidx.media3.common.Tracks(List.of(first,second)));assertEquals(List.of(1080,720),new ArrayList<>(options.keySet()));assertEquals(5000000,options.get(1080).mediaTrackGroup.getFormat(0).bitrate);
    }

}
