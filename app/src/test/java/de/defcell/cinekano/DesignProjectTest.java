package de.defcell.cinekano;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import android.content.Context;
import org.json.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,application=CinekanoApp.class)
@GraphicsMode(GraphicsMode.Mode.LEGACY)
public class DesignProjectTest {
    @Test public void pagesAndButtonsSurvivePortableExportAndLinksStayValid()throws Exception{DesignProject p=DesignProject.defaults();JSONObject page=p.addPage("Favoriten");String id=page.getString("id");p.addBlock("anime","button","Öffnen",id);p.addBlock(id,"heading","Meine Favoriten","anime");p.addBlock(id,"button","Zurück","anime");DesignProject restored=DesignProject.parse(p.export());assertEquals("Favoriten",restored.page(id).getString("title"));assertEquals(id,restored.page("anime").getJSONArray("blocks").getJSONObject(0).getString("target"));restored.moveBlock(id,1,-1);assertEquals("button",restored.page(id).getJSONArray("blocks").getJSONObject(0).getString("type"));restored.removePage(id);assertNull(restored.page(id));assertEquals("anime",restored.page("anime").getJSONArray("blocks").getJSONObject(0).getString("target"));}
    @Test public void schemaRejectsExecutableActionsAndUnknownTargets()throws Exception{DesignProject p=DesignProject.defaults();p.addBlock("anime","button","Bad","javascript:alert(1)");try{DesignProject.parse(p.export());fail();}catch(JSONException expected){}try{DesignProject.parse("{\"format\":\"other\",\"schema\":1}");fail();}catch(JSONException expected){}}
    @Test public void profilesAreIndependentAndExportContainsOnlyDesignData()throws Exception{Context c=RuntimeEnvironment.getApplication();DesignProject p=DesignProject.defaults();p.profile("phone").getJSONObject("colors").put("primary","#FF0000");p.save(c);DesignProject restored=DesignProject.load(c);assertEquals("#FF0000",restored.profile("phone").getJSONObject("colors").getString("primary"));assertEquals("#FB7185",restored.profile("tv").getJSONObject("colors").getString("primary"));assertFalse(restored.export().contains("cookie"));assertFalse(restored.export().contains("password"));}
}
