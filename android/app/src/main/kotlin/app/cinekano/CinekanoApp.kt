package app.cinekano

import android.app.Application
import app.cinekano.core.CatalogGateway
import app.cinekano.core.SiteClient
import app.cinekano.core.SeriesAccount

class CinekanoApp : Application() {
    @JvmField
    val site: SiteClient = SiteClient()

    internal val seriesAccount = SeriesAccount()
    internal val hasSeriesSession = false
    private val gateway = CatalogGateway()

    @Volatile
    private var activeProfileId = ""

    fun catalogs(): CatalogGateway = gateway
    fun activeProfileIdSnapshot(): String = activeProfileId
    fun accountScopeSnapshot(): String = site.accountScope()

    @Synchronized
    fun switchProfile(profileId: String) {
        ProfileStore.importLegacyData(this, profileId)
        activeProfileId = profileId
    }

    override fun onCreate() {
        super.onCreate()
        PhoneMetadata.init(this)
        switchProfile(ProfileStore.activeId(this))
        AppLanguage.init(this)
    }
}
