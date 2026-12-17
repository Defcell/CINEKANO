package app.cinekano

import android.app.Application
import app.cinekano.core.CatalogConfig
import app.cinekano.core.CatalogGateway
import app.cinekano.core.SiteClient
import org.json.JSONObject
import java.nio.charset.StandardCharsets

class CinekanoApp : Application() {
    @JvmField
    val site: SiteClient = SiteClient()

    private lateinit var sessions: SessionStore
    private var gateway: CatalogGateway? = null
    private var gatewaySite: SiteClient? = null

    @Volatile
    private var currentScope: String = "guest"

    @Synchronized
    fun catalogs(): CatalogGateway {
        val existing = gateway
        if (existing != null && gatewaySite === site) return existing
        try {
            assets.open("catalogs.json").use { input ->
                val raw = String(SiteClient.readLimited(input, 32768), StandardCharsets.UTF_8)
                val array = JSONObject(raw).getJSONArray("sources")
                val configs = ArrayList<CatalogConfig>(array.length())
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    val hosts = HashSet<String>()
                    val hs = item.getJSONArray("hosts")
                    for (j in 0 until hs.length()) {
                        hosts.add(hs.getString(j))
                    }
                    configs.add(CatalogConfig(item.getString("id"), item.getString("origin"), hosts))
                }
                return CatalogGateway(site, configs).also {
                    gateway = it
                    gatewaySite = site
                }
            }
        } catch (e: Exception) {
            throw IllegalStateException("Catalogue configuration unavailable", e)
        }
    }

    fun accountScopeSnapshot(): String = currentScope

    override fun onCreate() {
        super.onCreate()
        PhoneMetadata.init(this)
        sessions = SessionStore(this)
        site.restoreSession(sessions.load())
        currentScope = site.accountScope()
        site.onSessionChanged {
            currentScope = site.accountScope()
            sessions.save(site)
        }
    }
}
