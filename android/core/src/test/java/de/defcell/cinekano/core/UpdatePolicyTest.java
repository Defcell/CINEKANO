package de.defcell.cinekano.core;

import org.junit.Test;
import static org.junit.Assert.*;
import de.defcell.cinekano.core.UpdatePolicy.Candidate;

public class UpdatePolicyTest {
    private Candidate candidate(String variant,String pkg,long version,String url,String sha){return new Candidate(variant,pkg,version,"0.2.0",26,url,sha,5000000,"Neue Funktionen");}
    private String url="https://github.com/Example/cinekano/releases/download/native-v0.2.0/cinekano-TV.apk";
    private String sha="ab".repeat(32);
    @Test public void offersOnlyNewerMatchingNativePackages(){
        assertTrue(UpdatePolicy.valid("Example/cinekano",candidate("tv","de.defcell.cinekano.tv",2,url,sha),"tv","de.defcell.cinekano.tv",1,28));
        assertFalse(UpdatePolicy.valid("Example/cinekano",candidate("smartphone","de.defcell.cinekano.smartphone",2,url,sha),"tv","de.defcell.cinekano.tv",1,28));
        assertFalse(UpdatePolicy.valid("Example/cinekano",candidate("tv","de.aniworld.tv",7,url,sha),"tv","de.defcell.cinekano.tv",1,28));
        assertFalse(UpdatePolicy.valid("Example/cinekano",candidate("tv","de.defcell.cinekano.tv",1,url,sha),"tv","de.defcell.cinekano.tv",1,28));
    }
    @Test public void rejectsUntrustedHostsBadHashesAndDowngrades(){
        assertFalse(UpdatePolicy.valid("Example/cinekano",candidate("tv","de.defcell.cinekano.tv",2,url,"bad"),"tv","de.defcell.cinekano.tv",1,28));
        assertFalse(UpdatePolicy.assetUrl("Example/cinekano","https://github.com.evil.example/Example/cinekano/releases/download/x/file.apk"));
        assertFalse(UpdatePolicy.assetUrl("Example/cinekano","http://github.com/Example/cinekano/releases/download/x/file.apk"));
        assertFalse(UpdatePolicy.assetUrl("Example/cinekano","https://github.com/Other/Project/releases/download/x/file.apk"));
        assertFalse(UpdatePolicy.downloadHost("https://github.com@evil.example/update.apk"));
        assertTrue(UpdatePolicy.downloadHost("https://release-assets.githubusercontent.com/file?signature=signed"));
    }
    @Test public void unconfiguredChannelRejectsUpdates(){assertFalse(UpdatePolicy.valid("",candidate("tv","de.defcell.cinekano.tv",2,url,sha),"tv","de.defcell.cinekano.tv",1,28));}
    @Test public void rejectsUnsupportedAndroidVersion(){
        Candidate mobile=new Candidate("smartphone","de.defcell.cinekano.smartphone",2,"0.2.0",35,url,sha,5000000,"");
        assertFalse(UpdatePolicy.valid("Example/cinekano",mobile,"smartphone",mobile.packageName(),1,34));
    }

    @Test public void acceptsApi25TvUpdatesOnFireOs6() {
        Candidate tv = new Candidate("tv", "de.defcell.cinekano.tv", 19, "2.0.0", 25, url, sha, 5_000_000, "");
        assertTrue(UpdatePolicy.valid("Example/cinekano", tv, "tv", tv.packageName(), 18, 25));
    }
}
