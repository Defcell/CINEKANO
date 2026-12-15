package de.defcell.cinekano.core;

import java.io.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static de.defcell.cinekano.core.Models.*;

public class EpisodeNavigatorTest {
    private static final String ROOT="https://catalog.example/serie/space";
    private static Episode ep(int s,int e,boolean on){return new Episode("Episode "+e,ROOT+"/staffel-"+s+"/episode-"+e,""+e,"",on,false);}
    private CatalogSource source(){return new CatalogSource(){
        public String id(){return "series";}public String url(String u){return u;}
        public Home home(boolean force){throw new UnsupportedOperationException();}public AccountPage browse(String q,String next){throw new UnsupportedOperationException();}
        public Detail detail(String u){return new Detail(new Anime(ROOT,"Space","","","",""),List.of(new Link("1",ROOT+"/staffel-1"),new Link("2",ROOT+"/staffel-2")),u.endsWith("staffel-1")?List.of(ep(1,1,true),ep(1,2,true)):List.of(ep(2,1,false),ep(2,2,true),ep(2,3,false)));}
        public EpisodePage episode(String u){throw new UnsupportedOperationException();}public Media resolve(Provider p){throw new UnsupportedOperationException();}
    };}
    @Test public void crossesSeasonsInBothDirectionsAndSkipsUnavailableEpisodes()throws Exception{
        EpisodeNavigator nav=new EpisodeNavigator(source());assertNull(nav.around(ep(1,1,true).url()).previous());assertEquals(ep(2,2,true).url(),nav.around(ep(1,2,true).url()).next().url());assertEquals(ep(1,2,true).url(),nav.around(ep(2,2,true).url()).previous().url());assertNull(nav.around(ep(2,2,true).url()).next());
    }
    @Test public void neverGuessesAnUnknownEpisode()throws Exception{EpisodeNavigator.Neighbours n=new EpisodeNavigator(source()).around(ep(1,99,true).url());assertNull(n.previous());assertNull(n.next());}
}
