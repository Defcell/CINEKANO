package de.defcell.cinekano;

import android.app.Application;
import de.defcell.cinekano.core.*;
import java.util.*;
import org.json.*;
import java.nio.charset.StandardCharsets;

public class CinekanoApp extends Application {
    public final SiteClient site=new SiteClient();private SessionStore sessions;
    private CatalogGateway gateway;private SiteClient gatewaySite;
    public synchronized CatalogGateway catalogs(){
        if(gateway!=null&&gatewaySite==site)return gateway;
        try(var in=getAssets().open("catalogs.json")){
            JSONArray array=new JSONObject(new String(SiteClient.readLimited(in,32768),StandardCharsets.UTF_8)).getJSONArray("sources");
            List<CatalogConfig> configs=new ArrayList<>();
            for(int i=0;i<array.length();i++){JSONObject item=array.getJSONObject(i);Set<String> hosts=new HashSet<>();JSONArray hs=item.getJSONArray("hosts");for(int j=0;j<hs.length();j++)hosts.add(hs.getString(j));configs.add(new CatalogConfig(item.getString("id"),item.getString("origin"),hosts));}
            gateway=new CatalogGateway(site,configs);gatewaySite=site;return gateway;
        }catch(Exception e){throw new IllegalStateException("Catalogue configuration unavailable",e);}
    }
    private volatile String currentScope="guest";
    public String accountScopeSnapshot(){return currentScope;}
    @Override public void onCreate(){super.onCreate();sessions=new SessionStore(this);site.restoreSession(sessions.load());currentScope=site.accountScope();site.onSessionChanged(()->{currentScope=site.accountScope();sessions.save(site);});}

}
