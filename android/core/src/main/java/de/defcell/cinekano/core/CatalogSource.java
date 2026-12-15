package de.defcell.cinekano.core;

import java.io.IOException;
import static de.defcell.cinekano.core.Models.*;

/** A public catalogue has no access to the anime account or its cookies. */
public interface CatalogSource {
    String id();
    String url(String candidate);
    Home home(boolean force) throws IOException;
    AccountPage browse(String query,String next) throws IOException;
    default java.util.List<Link> genres() throws IOException{return java.util.List.of();}
    default AccountPage browse(String query,String next,String genre)throws IOException{return browse(query,next);}
    Detail detail(String url) throws IOException;
    EpisodePage episode(String url) throws IOException;
    Media resolve(Provider offer) throws IOException;
    default void acceptBrowserSession(String origin,String cookies){}
}
