package de.defcell.cinekano.core;

import java.io.IOException;
import java.util.*;
import static de.defcell.cinekano.core.Models.*;

public final class CatalogGateway {
    private final Map<String,CatalogSource> sources=new HashMap<>();
    private final Map<String,PublicCollections> publicLists=new HashMap<>();
    public PublicCollections publicCollections(String id){return Objects.requireNonNull(publicLists.get(id));}
    public CatalogGateway(SiteClient site,List<CatalogConfig> configs){this(site,configs,new HttpTransport());}
    public CatalogGateway(SiteClient site,List<CatalogConfig> configs,HttpTransport transport){
        publicLists.put("anime",new PublicCollections(new CatalogConfig("anime",SiteParser.BASE+"/",Set.of("aniworld.to")),transport));
        for(CatalogConfig config:configs)if(config.id().equals("series"))publicLists.put("series",new PublicCollections(config,transport));
        sources.put("anime",new CatalogSource(){
            public String id(){return "anime";}public String url(String u){return SiteParser.siteUrl(u);}
            public Home home(boolean force)throws IOException{return site.home(force);}
            public AccountPage browse(String q,String next)throws IOException{return new AccountPage(q.isBlank()?site.catalog():SiteParser.search(site.catalog(),q),"");}
            public List<Link> genres()throws IOException{return site.genres();}
            public AccountPage browse(String q,String next,String genre)throws IOException{return genre.isBlank()?browse(q,next):site.browseGenre(q,genre);}
            public Detail detail(String u)throws IOException{return site.detail(u);}
            public EpisodePage episode(String u)throws IOException{return site.episode(u);}
            public Media resolve(Provider p)throws IOException{return site.resolve(p);}
        });
        for(CatalogConfig c:configs){CatalogSource source=switch(c.id()){case "movies"->new MovieCatalog(c,transport);case "series"->new SeriesCatalog(c,transport);default->throw new IllegalArgumentException("Unknown catalogue");};sources.put(c.id(),source);}
    }
    public CatalogSource source(String id){CatalogSource s=sources.get(id);if(s==null)throw new IllegalArgumentException("Unknown catalogue");return s;}
}
