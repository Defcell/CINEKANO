package de.defcell.cinekano.core;

import java.util.List;

public final class Models {
    private Models() {}
    public record Anime(String url, String title, String poster, String backdrop, String description, String label, String aliases, long seriesId,String portraitBackdrop) {
        public Anime(String url,String title,String poster,String backdrop,String description,String label){this(url,title,poster,backdrop,description,label,title,0,"");}
        public Anime(String url,String title,String poster,String backdrop,String description,String label,String aliases,long seriesId){this(url,title,poster,backdrop,description,label,aliases,seriesId,"");}
    }
    public record Shelf(String title, List<Anime> items) { public Shelf { items = List.copyOf(items); } }
    public record Home(List<Anime> featured, List<Shelf> shelves) {
        public Home { featured = List.copyOf(featured); shelves = List.copyOf(shelves); }
    }
    public record Link(String title, String url) {}
    public record Episode(String title,String url,String number,String languages,boolean available,boolean seen,String releasedAt) {
        public Episode(String title,String url,String number,String languages,boolean available,boolean seen){this(title,url,number,languages,available,seen,"");}
        public Episode(String title,String url,String number,String languages){this(title,url,number,languages,url!=null&&!url.isBlank(),false);}
    }
    public record Detail(Anime anime, List<Link> seasons, List<Episode> episodes) {
        public Detail { seasons = List.copyOf(seasons); episodes = List.copyOf(episodes); }
    }
    public record Provider(String name, String language, String url, String trackKey, String linkId) {
        public Provider(String name,String language,String url){this(name,language,url,language,"");}
    }
    public record EpisodePage(String title, List<Provider> providers,long seriesId,long episodeId,int seasonNumber,int episodeNumber) {
        public EpisodePage(String title,List<Provider> providers){this(title,providers,0,0,0,0);}
        public EpisodePage { providers = List.copyOf(providers); }
    }
    public record LoginForm(String action, String token) {}
    public record Media(String url, String referer, String mimeType) {
        public Media(String url,String referer){this(url,referer,"");}
    }
    public record AccountPage(List<Anime> items,String nextUrl) { public AccountPage {items=List.copyOf(items);} }
    public record Membership(boolean watchlisted,boolean subscribed) {}
    public record Collection(long id,String title,int count) {}
    public record CollectionDetails(long id,String title,String description,boolean isPublic) {}
    public record Comment(long id,String author,String body,boolean spoiler) {}
    public record CommentsPage(List<Comment> items,int nextPage) {public CommentsPage{items=List.copyOf(items);}}
    public record CalendarEpisode(String date,String time,String title,String url,String poster,String language,boolean released) {}
}
