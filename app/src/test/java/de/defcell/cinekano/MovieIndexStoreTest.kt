package de.defcell.cinekano
import de.defcell.cinekano.core.Models.Anime
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[34],application=CinekanoApp::class)
class MovieIndexStoreTest {
 @Test fun fullIndexSurvivesReopeningAndGenresStaySeparate(){
  val app=RuntimeEnvironment.getApplication()
  val titles=(1..60).map{Anime("https://movies.example/films/$it-title.html","Title $it","","","","2026")}
  MovieIndexStore(app,"").write(titles)
  val restored=MovieIndexStore(app,"").read()!!
  assertEquals(60,restored.first.size);assertEquals("Title 60",restored.first.last().title());assertTrue(restored.second)
  assertNull(MovieIndexStore(app,"Action").read())
 }
 @Test fun damagedCacheIsIgnored(){
  val app=RuntimeEnvironment.getApplication();MovieIndexStore(app,"").write(emptyList())
  java.io.File(app.filesDir,"public_catalogues").listFiles()!!.first{it.name.endsWith(".json")}.writeText("broken")
  assertNull(MovieIndexStore(app,"").read())
 }
}
