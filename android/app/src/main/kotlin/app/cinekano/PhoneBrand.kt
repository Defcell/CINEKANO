package app.cinekano

import android.content.Context

internal enum class PhoneBrand(
    val label: String,
    private val germanLabel: String,
    val top: Int,
    val background: Int,
    val surface: Int,
    val secondary: Int,
    val accent: Int,
    val text: Int,
) {
    BLUE("Blue", "Blau", 0xff202d38.toInt(), 0xff0c1218.toInt(), 0xff384959.toInt(), 0xff6a89a7.toInt(), 0xff88bdf2.toInt(), 0xffbdddfc.toInt()),
    CHOCOLATE("Chocolate", "Schokolade", 0xff261606.toInt(), 0xff100802.toInt(), 0xff38240d.toInt(), 0xff713600.toInt(), 0xffc05800.toInt(), 0xfffdfbd4.toInt()),
    DARK_BLUE("Dark Blue", "Dunkelblau", 0xff181859.toInt(), 0xff080726.toInt(), 0xff0f0e47.toInt(), 0xff272757.toInt(), 0xff505081.toInt(), 0xff8686ac.toInt()),
    GREEN("Green", "Grün", 0xff182b1e.toInt(), 0xff0a140d.toInt(), 0xff253d2c.toInt(), 0xff2e6f40.toInt(), 0xff68ba7f.toInt(), 0xffcfffdc.toInt()),
    PURPLE("Purple", "Lila", 0xff240836.toInt(), 0xff0f0317.toInt(), 0xff9400d3.toInt(), 0xffd8bfd8.toInt(), 0xffed80e9.toInt(), 0xffd3d3ff.toInt()),
    RED("Red", "Rot", 0xff2b040b.toInt(), 0xff120003.toInt(), 0xff38000a.toInt(), 0xff9b1313.toInt(), 0xffcd1c18.toInt(), 0xffffa896.toInt()),
    TEAL("Teal", "Petrol", 0xff153138.toInt(), 0xff07171b.toInt(), 0xff23444b.toInt(), 0xff34747b.toInt(), 0xff70d0d2.toInt(), 0xffd0f7f5.toInt()),
    AMBER("Amber", "Bernstein", 0xff37290c.toInt(), 0xff171002.toInt(), 0xff4a3715.toInt(), 0xff8a601e.toInt(), 0xffffc45f.toInt(), 0xffffebbd.toInt()),
    CORAL("Coral", "Koralle", 0xff402520.toInt(), 0xff1a0e0b.toInt(), 0xff543229.toInt(), 0xff8d5546.toInt(), 0xffff997f.toInt(), 0xffffe2d9.toInt()),
    ROSE("Rose", "Rosa", 0xff3d2634.toInt(), 0xff1a0d16.toInt(), 0xff513244.toInt(), 0xff875470.toInt(), 0xffefa0c9.toInt(), 0xffffe0f0.toInt()),
    SLATE("Slate", "Schiefer", 0xff282c34.toInt(), 0xff101218.toInt(), 0xff3b424d.toInt(), 0xff646f81.toInt(), 0xffb7c8e1.toInt(), 0xffe6edf7.toInt());

    fun label(en: Boolean): String = AppLanguage.text(germanLabel, label)

    fun save(context: Context) {
        ProfileStore.preferences(context)
            .edit()
            .putString("phone_brand", name)
            .apply()
    }

    companion object {
        fun read(context: Context): PhoneBrand {
            val saved = ProfileStore.preferences(context)
                .getString("phone_brand", BLUE.name)
            return try {
                if (saved != null) valueOf(saved) else BLUE
            } catch (_: IllegalArgumentException) {
                BLUE
            }
        }
    }
}
