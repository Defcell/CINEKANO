package app.cinekano

import android.content.Context

internal enum class PhoneBrand(
    val label: String,
    val top: Int,
    val background: Int,
    val surface: Int,
    val secondary: Int,
    val accent: Int,
    val text: Int,
) {
    BLUE("Blue", 0xff202d38.toInt(), 0xff0c1218.toInt(), 0xff384959.toInt(), 0xff6a89a7.toInt(), 0xff88bdf2.toInt(), 0xffbdddfc.toInt()),
    CHOCOLATE("Chocolate", 0xff261606.toInt(), 0xff100802.toInt(), 0xff38240d.toInt(), 0xff713600.toInt(), 0xffc05800.toInt(), 0xfffdfbd4.toInt()),
    DARK_BLUE("Dark Blue", 0xff181859.toInt(), 0xff080726.toInt(), 0xff0f0e47.toInt(), 0xff272757.toInt(), 0xff505081.toInt(), 0xff8686ac.toInt()),
    GREEN("Green", 0xff182b1e.toInt(), 0xff0a140d.toInt(), 0xff253d2c.toInt(), 0xff2e6f40.toInt(), 0xff68ba7f.toInt(), 0xffcfffdc.toInt()),
    PURPLE("Purple", 0xff240836.toInt(), 0xff0f0317.toInt(), 0xff9400d3.toInt(), 0xffd8bfd8.toInt(), 0xffed80e9.toInt(), 0xffd3d3ff.toInt()),
    RED("Red", 0xff2b040b.toInt(), 0xff120003.toInt(), 0xff38000a.toInt(), 0xff9b1313.toInt(), 0xffcd1c18.toInt(), 0xffffa896.toInt());

    fun save(context: Context) {
        context.getSharedPreferences("preferences", Context.MODE_PRIVATE)
            .edit()
            .putString("phone_brand", name)
            .apply()
    }

    companion object {
        fun read(context: Context): PhoneBrand {
            val saved = context.getSharedPreferences("preferences", Context.MODE_PRIVATE)
                .getString("phone_brand", BLUE.name)
            return try {
                if (saved != null) valueOf(saved) else BLUE
            } catch (_: IllegalArgumentException) {
                BLUE
            }
        }
    }
}
