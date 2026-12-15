package de.defcell.cinekano;

final class Languages {
    static String label(String key,String fallback,boolean en){return switch(key){case "de"->"🇩🇪 "+(en?"German · Dub":"Deutsch · Dub");case "en"->"🇬🇧 "+(en?"English · Dub":"Englisch · Dub");case "ja"->"🇯🇵 "+(en?"Japanese · Original":"Japanisch · Original");case "ja+de"->"🇯🇵 🇩🇪 "+(en?"Japanese · German subs":"Japanisch · Deutsche Untertitel");case "ja+en"->"🇯🇵 🇬🇧 "+(en?"Japanese · English subs":"Japanisch · Englische Untertitel");default->fallback;};}
}
