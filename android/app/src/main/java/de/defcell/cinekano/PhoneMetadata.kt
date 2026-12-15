package de.defcell.cinekano

import androidx.compose.runtime.*
import de.defcell.cinekano.core.HttpTransport
import de.defcell.cinekano.core.MetadataClient
import de.defcell.cinekano.core.DirectMetadataClient
import de.defcell.cinekano.core.Models.Anime
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

internal object PhoneMetadata {
    internal var enabled=BuildConfig.METADATA_ENABLED
    private val slots=Semaphore(2)
    private val cache=object:LinkedHashMap<String,MetadataClient.Artwork>(64,.75f,true){override fun removeEldestEntry(e:MutableMap.MutableEntry<String,MetadataClient.Artwork>?)=size>128}
    suspend fun load(anime:Anime,media:String,en:Boolean,customTitle:String = ""):MetadataClient.Artwork?{
        if(!enabled)return null
        val key=anime.url()+"#"+media+"#"+en+"#"+customTitle
        synchronized(cache){cache[key]?.let{return it}}
        return slots.withPermit{withContext(Dispatchers.IO){
            try{
                val names=(listOf(anime.title(),customTitle)+anime.aliases().split("|",";"," / ")).map{it.trim()}.filter{it.isNotBlank()}.distinct().take(3)
                val year=Regex("\\b(?:19|20)\\d{2}\\b").find(anime.label())?.value?.toIntOrNull()?:0
                (if(BuildConfig.METADATA_ENDPOINT.isNotBlank())MetadataClient(BuildConfig.METADATA_ENDPOINT,HttpTransport()).lookup(names,if(media=="movies")"movie" else "tv",year,en) else DirectMetadataClient(BuildConfig.TMDB_KEY,BuildConfig.WATCHMODE_KEY,HttpTransport()).lookup(names,if(media=="movies")"movie" else "tv",year,en)).also{synchronized(cache){cache[key]=it}}
            }catch(cancelled:CancellationException){throw cancelled}catch(_:Exception){null}catch(_:LinkageError){null}
        }}
    }
}
@Composable internal fun heroMetadata(anime:Anime,media:String,en:Boolean,customTitle:String = ""):MetadataClient.Artwork?{
    val result by produceState<MetadataClient.Artwork?>(null,anime.url(),media,en,customTitle){value=PhoneMetadata.load(anime,media,en,customTitle)}
    return result
}


@Composable
internal fun catalogueDisplayTitle(model: PhoneModel, item: Anime): String {
    if (!tvUi) return item.title()
    val own = model.customTitle(item.url())
    if (own.isNotBlank()) return own
    val metadata = heroMetadata(item, model.media, model.en)
    return metadata?.title().orEmpty().ifBlank { item.title() }
}
