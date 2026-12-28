package app.melodie

import androidx.annotation.DrawableRes
import androidx.annotation.RawRes

enum class License(val label: String, val url: String?) {
    CC0("CC0 1.0", "https://creativecommons.org/publicdomain/zero/1.0/"),
    PUBLIC_DOMAIN("Public domain", null),
    CC_BY_3("CC BY 3.0", "https://creativecommons.org/licenses/by/3.0/"),
    CC_BY_4("CC BY 4.0", "https://creativecommons.org/licenses/by/4.0/"),
    CC_BY_SA_3("CC BY-SA 3.0", "https://creativecommons.org/licenses/by-sa/3.0/"),
}

/** [id] is stored in settings and backups, so it must never change. */
class AmbientSound(
    val id: String,
    val group: String,
    val name: String,
    @param:RawRes val resId: Int,
    @param:DrawableRes val iconId: Int,
    val author: String,
    val license: License,
    val sourceUrl: String,
)

/**
 * The bundled sounds. To add one, put the file in res/raw and add an entry here.
 * Attributions mirror credits.md.
 */
object SoundCatalog {
    val sounds = listOf(
        AmbientSound(
            "rain", "Rain and storm", "Rain", R.raw.rain, R.drawable.ic_water_drop,
            "alex36917 (edited by Porrumentzio)", License.CC_BY_4,
            "https://freesound.org/people/alex36917/sounds/524605/",
        ),
        AmbientSound(
            "rain_car_roof", "Rain and storm", "Rain on car roof", R.raw.rain_car_roof, R.drawable.ic_directions_car,
            "Beeld en Geluid", License.CC_BY_SA_3,
            "https://commons.wikimedia.org/wiki/File:Dion-Bouton,_regen_op_het_linnen_autodak_-_SoundCloud_-_Beeld_en_Geluid.ogg",
        ),
        AmbientSound(
            "storm", "Rain and storm", "Storm", R.raw.storm, R.drawable.ic_thunderstorm,
            "Digifish music (edited by Porrumentzio)", License.CC_BY_4,
            "https://freesound.org/people/digifishmusic/sounds/41739/",
        ),
        AmbientSound(
            "storm_long", "Rain and storm", "Summer thunder", R.raw.storm_long, R.drawable.ic_thunderstorm,
            "stephan", License.PUBLIC_DOMAIN,
            "https://commons.wikimedia.org/wiki/File:Thunderstorm_after_hot_summer_day_17_minutes_01_of_04.ogg",
        ),
        AmbientSound(
            "wind", "Rain and storm", "Wind", R.raw.wind, R.drawable.ic_air,
            "felix.blume (trimmed to 0-45 s)", License.CC0,
            "https://freesound.org/s/217506/",
        ),
        AmbientSound(
            "waves", "Water", "Sea waves", R.raw.waves, R.drawable.ic_waves,
            "Luftrum (edited by Porrumentzio)", License.CC_BY_4,
            "https://freesound.org/people/Luftrum/sounds/48412/",
        ),
        AmbientSound(
            "stream", "Water", "Stream", R.raw.stream, R.drawable.ic_water,
            "gluckose", License.CC0,
            "https://freesound.org/people/gluckose/sounds/333987/",
        ),
        AmbientSound(
            "boat", "Water", "Boat", R.raw.boat, R.drawable.ic_sailing,
            "Falcet (edited by Porrumentzio)", License.CC0,
            "https://freesound.org/people/Falcet/sounds/439365/",
        ),
        AmbientSound(
            "boat_motor", "Water", "Boat engine", R.raw.boat_motor, R.drawable.ic_directions_boat,
            "Work With Sounds / Werstas", License.CC_BY_4,
            "https://commons.wikimedia.org/wiki/File:WWS_MSThtistart.ogg",
        ),
        AmbientSound(
            "birds", "Nature", "Birds", R.raw.birds, R.drawable.ic_raven,
            "kvgarlic (edited by Porrumentzio)", License.CC0,
            "https://freesound.org/people/kvgarlic/sounds/156826/",
        ),
        AmbientSound(
            "forest", "Nature", "Forest", R.raw.forest, R.drawable.ic_forest,
            "sinewave1kHz", License.CC0,
            "https://freesound.org/s/202989/",
        ),
        AmbientSound(
            "cricket", "Nature", "Crickets", R.raw.cricket, R.drawable.ic_grass,
            "mkin@cent... (name as published by radio aporee)", License.CC_BY_SA_3,
            "https://archive.org/details/aporee_10410_12388",
        ),
        AmbientSound(
            "summer_night_field", "Nature", "Summer night", R.raw.summer_night_field, R.drawable.ic_nights_stay,
            "mail@deadcolo... (name as published by radio aporee)", License.CC_BY_SA_3,
            "https://archive.org/details/aporee_2500_3490",
        ),
        AmbientSound(
            "fireplace", "Cozy indoors", "Fireplace", R.raw.fireplace, R.drawable.ic_fireplace,
            "ezwa", License.PUBLIC_DOMAIN,
            "https://soundbible.com/1543-Fireplace.html",
        ),
        AmbientSound(
            "fireplace_long", "Cozy indoors", "Open fire", R.raw.fireplace_long, R.drawable.ic_local_fire_department,
            "inchadney", License.CC0,
            "https://archive.org/details/FireFavorite",
        ),
        AmbientSound(
            "fan", "Cozy indoors", "Fan", R.raw.fan, R.drawable.ic_mode_fan,
            "LilMati", License.CC0,
            "https://freesound.org/s/515859/",
        ),
        AmbientSound(
            "laundry_room", "Cozy indoors", "Laundry room", R.raw.laundry_room, R.drawable.ic_local_laundry_service,
            "moviebuffgavin", License.CC0,
            "https://freesound.org/s/411914/",
        ),
        AmbientSound(
            "coffee_shop", "Places and travel", "Restaurant", R.raw.coffee_shop, R.drawable.ic_restaurant,
            "stephan", License.PUBLIC_DOMAIN,
            "https://soundbible.com/1664-Restaurant-Ambiance.html",
        ),
        AmbientSound(
            "coffee_shop_long", "Places and travel", "Coffee shop", R.raw.coffee_shop_long, R.drawable.ic_local_cafe,
            "udo noll", License.CC_BY_3,
            "https://archive.org/details/aporee_72_30074",
        ),
        AmbientSound(
            "city", "Places and travel", "City", R.raw.city, R.drawable.ic_location_city,
            "gezortenplotz (edited by Porrumentzio)", License.CC_BY_3,
            "https://freesound.org/people/gezortenplotz/sounds/44796/",
        ),
        AmbientSound(
            "city_street", "Places and travel", "City street", R.raw.city_street, R.drawable.ic_traffic,
            "cori", License.PUBLIC_DOMAIN,
            "https://commons.wikimedia.org/wiki/File:Sunday_in_the_city_street_noise1.ogg",
        ),
        AmbientSound(
            "train", "Places and travel", "Train", R.raw.train, R.drawable.ic_train,
            "SDLx (trimmed to 8-60 s)", License.CC_BY_3,
            "https://freesound.org/s/259988/",
        ),
        AmbientSound(
            "train_horn", "Places and travel", "Train horn", R.raw.train_horn, R.drawable.ic_campaign,
            "Rvassar", License.CC_BY_SA_3,
            "https://commons.wikimedia.org/wiki/File:2010_UP844_Whistle.ogg",
        ),
        AmbientSound(
            "airplane", "Places and travel", "Airplane", R.raw.airplane, R.drawable.ic_flight,
            "ikbenraar", License.CC0,
            "https://freesound.org/s/133496/",
        ),
        AmbientSound(
            "acoustic_guitar", "Music", "Acoustic guitar", R.raw.acoustic_guitar, R.drawable.ic_queue_music,
            "yunclas", License.CC0,
            "https://freesound.org/s/653928/",
        ),
        AmbientSound(
            "warm_piano", "Music", "Warm piano", R.raw.warm_piano, R.drawable.ic_piano,
            "Cody Bromley (for Blankie)", License.CC0,
            "https://freesound.org/people/blankie.rest/sounds/859607/",
        ),
        AmbientSound(
            "ambient_music", "Music", "Ambient music", R.raw.ambient_music, R.drawable.ic_music_note,
            "ChristmasKrumble666", License.CC0,
            "https://freesound.org/s/742808/",
        ),
    )

    val byId = sounds.associateBy { it.id }
    val groups = sounds.groupBy { it.group }
}
