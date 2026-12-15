package de.defcell.cinekano.core;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;
import static de.defcell.cinekano.core.Models.*;

public class SiteParserTest {
    @Test public void restrictsSiteRequestsToHttpsOrigin(){
        assertEquals("https://aniworld.to/anime/test",SiteParser.siteUrl("/anime/test"));
        for(String url:List.of("https://evil.example/login","//evil.example/x","http://aniworld.to/login","https://aniworld.to@evil.example/","javascript:alert(1)","https://aniworld.to:444/"))assertEquals("",SiteParser.siteUrl(url));
    }
    @Test public void shelvesIgnoreHiddenRankingTabsAndDecodeTitles(){
        String html="<section class='v2-section'><h2>Angesagt</h2><div class='tab-pane active'><a class='v2-poster' href='/anime/test'><img src='/poster.jpg'><span class='v2-poster__title'><span class='visually-hidden'>1.</span>A &amp; B</span></a></div><div class='tab-pane'><a class='v2-poster' href='/anime/wrong'>Other ranking</a></div></section>";
        Home home=SiteParser.home(html);
        assertEquals(1,home.shelves().size());assertEquals(1,home.shelves().get(0).items().size());
        assertEquals("A & B",home.featured().get(0).title());assertEquals("https://aniworld.to/poster.jpg",home.featured().get(0).poster());
    }
    @Test public void catalogRejectsAdsAndEpisodeLinks(){
        var all=SiteParser.catalog("<a href='https://other.example/anime/ad'>Ad</a><a href='/anime/real'>Real &amp; Great</a><a href='/anime/real/staffel-1'>Season</a><a href='/anime/real'>Duplicate</a><script>noise</script>");
        assertEquals(1,all.size());assertEquals("Real & Great",all.get(0).title());
        assertEquals(1,SiteParser.search(all," GREAT ").size());assertTrue(SiteParser.search(all," ").isEmpty());
    }
    @Test public void parsesLazyPosterSeasonAndEpisodeRow(){
        String html="<h1 class='series-hero__title'>Anime</h1><div class='series-hero__poster'><img src='data:image/gif,x' data-src='/cover.jpg'></div><p data-desc-text>Beschreibung</p><nav id='season-nav'><a href='/anime/show/staffel-2'>2</a></nav><table><tr class='episode-row' onclick=\"window.location='/anime/show/staffel-2/episode-3'\"><th class='episode-number-cell'>3</th><td><strong class='episode-title-ger'>Der Anfang</strong></td><td class='episode-language-cell'>DUB</td></tr></table>";
        Detail d=SiteParser.detail(html,"https://aniworld.to/anime/show");
        assertEquals("https://aniworld.to/cover.jpg",d.anime().poster());assertEquals("Beschreibung",d.anime().description());assertEquals("Staffel 2",d.seasons().get(0).title());
        assertEquals("Der Anfang",d.episodes().get(0).title());assertEquals("3",d.episodes().get(0).number());
    }
    @Test public void providersExcludeForeignRedirectInjection(){
        var p=SiteParser.episode("<h1>Episode</h1><button data-play-url='/r?t=token' data-provider-name='VOE' data-language-label='Deutsch'></button><button data-play-url='https://other.example/track'></button>",SiteParser.BASE);
        assertEquals(1,p.providers().size());assertEquals("Deutsch",p.providers().get(0).language());
    }
    @Test public void loginNeedsActualCsrfFormAndPositiveAuthenticationEvidence(){
        LoginForm f=SiteParser.loginForm("<form action='/login'><input name='_token' value='abc'></form>");
        assertEquals(SiteParser.BASE+"/login",f.action());assertEquals("abc",f.token());
        assertFalse(SiteParser.authenticated("<h1>Welcome</h1><form action='/login'></form>"));
        assertTrue(SiteParser.authenticated("<aside data-auth='1'></aside>"));
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsForeignLoginForm(){SiteParser.loginForm("<form action='https://evil.example/login'><input name='_token' value='abc'></form>");}
    @Test public void directMediaIsRelativeHttpsOnly(){
        assertEquals("https://video.example/file.m3u8",SiteParser.media("<video><source src='/file.m3u8'></video>","https://video.example/embed/1").orElseThrow());
        assertTrue(SiteParser.media("<video src='http://video.example/file.mp4'></video>",SiteParser.BASE).isEmpty());
        assertTrue(SiteParser.media("<script>eval('media')</script><iframe src='https://other.example'></iframe>",SiteParser.BASE).isEmpty());
    }
    @Test public void accountRowsUseSeriesMetadataInsteadOfOpenButtons(){
        String html="<main><article><a href='/anime/alpha'>Open</a><h3>Alpha &amp; Omega</h3><img src='/alpha.jpg' alt='Alpha &amp; Omega'><a href='/anime/alpha'>Open</a></article><article><a href='/anime/beta'>Open</a><h3>Beta</h3><img src='/beta.jpg'></article><a rel='next' href='/account/subscribed?page=2'>Next</a></main>";
        AccountPage page=SiteParser.accountList(html,SiteParser.BASE+"/account/subscribed");
        assertEquals(2,page.items().size());assertEquals("Alpha & Omega",page.items().get(0).title());assertEquals("Beta",page.items().get(1).title());assertEquals(SiteParser.BASE+"/alpha.jpg",page.items().get(0).poster());assertEquals(SiteParser.BASE+"/account/subscribed?page=2",page.nextUrl());
    }
    @Test public void accountRowsDoNotBorrowAnotherSeriesTitle(){
        AccountPage page=SiteParser.accountList("<main><a href='/anime/unknown'>Open</a><article><h3>Another series</h3><a href='/anime/other'>Open</a></article></main>",SiteParser.BASE+"/account/watchlist");
        assertEquals(2,page.items().size());assertEquals("",page.items().get(0).title());assertEquals("Another series",page.items().get(1).title());
    }

    @Test public void seasonPickerCanonicalizesDuplicatesAndKeepsAllSeasons(){
        Detail d=SiteParser.detail("<h1>Show</h1><nav id='season-nav'><a href='/anime/show'>1</a><a href='/anime/show/staffel-1'>1</a><a href='/anime/show/staffel-1?track=de'>Staffel 1</a><a href='/anime/show/staffel-2'>2</a><a href='/anime/other/staffel-3'>3</a></nav>",SiteParser.BASE+"/anime/show/staffel-1");
        assertEquals(2,d.seasons().size());assertEquals("Staffel 1",d.seasons().get(0).title());assertEquals(SiteParser.BASE+"/anime/show/staffel-2",d.seasons().get(1).url());
    }
    @Test public void unreleasedEpisodesRemainVisibleButDisabled(){
        Detail d=SiteParser.detail("<h1>Show</h1><table><tr class='episode-row upcoming'><td class='episode-number-cell'>2</td><td class='episode-title-ger'>Future</td></tr><tr class='episode-row' onclick=\"window.location='/anime/show/staffel-1/episode-1'\"><td class='episode-number-cell'>1</td><td class='episode-title-ger'>Ready</td><td data-seen='1'></td></tr></table>",SiteParser.BASE+"/anime/show/staffel-1");
        assertEquals(2,d.episodes().size());assertFalse(d.episodes().get(0).available());assertTrue(d.episodes().get(1).available());assertTrue(d.episodes().get(1).seen());
    }

}
