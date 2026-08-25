package com.ruben.foocontrol.util

object Translation {

    private val en = mapOf(
        // Navigation
        "player" to "Song",
        "explorer" to "Explore",
        "search" to "Search",
        "menu" to "Menu",

        // Player
        "now_playing" to "NOW PLAYING",
        "unknown_title" to "Unknown Title",
        "unknown_artist" to "Unknown Artist",
        "connecting" to "Connecting to foobar2000...",
        "no_track_playing" to "No Track Playing",
        "up_next" to "Up Next:",
        "random_track" to "Random Track 🔀",
        "hold_queue" to "Hold to view queue",

        // Explorer
        "explore_library" to "Explore Library",
        "all_albums" to "All Albums",
        "artists" to "Artists",
        "folders" to "Folder Structure",
        "artist_albums" to "Artist Albums",
        "back" to "Back",
        "sync_library" to "Sync Library",
        "deep_sync" to "Deep Sync Settings",
        "shuffle_artist" to "Shuffle Artist",
        "change_layout" to "Change Layout",
        "layout_cols" to "Columns",

        // Search
        "search_placeholder" to "Search songs, artists, albums...",
        "no_matches" to "No matches found for",
        "search_desc" to "Search your local library instantly",

        // Queue
        "songs_order" to "Songs Order",
        "no_upcoming" to "No upcoming songs",
        "shuffle_mode" to "Shuffle Mode",
        "shuffle_desc" to "Next tracks will be selected randomly",
        "next_badge" to "NEXT",
        "cued_badge" to "CUED",

        // Album View
        "play" to "Play",
        "shuffle" to "Shuffle",
        "building" to "Building...",
        "offline_cache" to "Offline Cache",
        "disc" to "Disc",
        "track" to "track",
        "tracks" to "tracks",
        "collections" to "Collections",
        "files_found" to "Files Found",

        // Deep Sync
        "deep_search_title" to "Deep Library Search",
        "deep_search_help" to "Paste the folder paths to your music collection (one per line):",
        "start_deep_scan" to "Start Deep Scan",
        "cancel" to "Cancel",

        // Sorting
        "sort_by" to "Sort by:",
        "sort_name" to "Name (A-Z)",
        "sort_year" to "Year (Newest)",
        "sort_artist" to "Artist (A-Z)",
        "sort_tracks" to "Size (# Tracks)",
        "unknown_year" to "Unknown Year",

        // Filters
        "filter_type" to "Filter:",
        "filter_all" to "All",
        "filter_albums" to "Albums",
        "filter_singles" to "Singles",

        // Settings
        "settings_title" to "Menu & Settings",
        "customization" to "Customization",
        "adaptive_ui" to "Adaptive UI Color",
        "adaptive_ui_help" to "Pull accent colors from the currently playing album cover.",
        "regional" to "Regional",
        "language" to "Language / Translation",
        "language_help" to "Display language of the interface.",
        "server_conn" to "Server Connection",
        "server_help" to "The app needs to connect to the foobar2000 Beefweb API.",
        "server_url" to "Server URL",
        "connected" to "Connected",
        "disconnected" to "Disconnected",
        "checking" to "Checking...",
        "save_settings" to "Save Settings",
        "auto_discover" to "Auto-Discover Server",
        "scanning" to "Scanning...",
        "about" to "About",
        "premium_desc" to "Premium foobar2000 controller for Android & PWA.",
        "settings_saved" to "Settings saved!",

        // Sync Status
        "starting_sync" to "Starting Sync...",
        "sync_failed" to "Sync Failed",
        "sync_error" to "Error:",
        "starting_deep_sync" to "Starting Deep Sync...",
        "caching_artwork" to "Caching artwork...",
        "artwork_caching" to "Artwork caching...",

        // Context Menu
        "play_next" to "Play Next",
        "add_to_queue" to "Add to Queue",
        "play_shuffle" to "Play & Shuffle",
        "menu_play_now" to "Play Now",
        "menu_play_shuffled" to "Play Shuffled",
        "menu_add_shuffled" to "Add Shuffled",
        "add_to_playlist" to "Add to Playlist",

        // Storage & Quality
        "storage_quality" to "Storage & Quality",
        "artwork_quality_label" to "Artwork Quality",
        "quality_help" to "Choose the resolution for stored covers. Higher resolutions look better but take more space.",
        "clear_cache_prompt" to "Applying new quality settings will clear your current artwork cache. This requires a fresh artwork sync to take effect.",
        "confirm_resync" to "Confirm & Resync Artwork",
        "quality_540" to "540p (Smallest)",
        "quality_800" to "800p (Recommended)",
        "quality_1080" to "1080p (High)",
        "quality_1200" to "1200p (Ultra)",
        "quality_max" to "Original Quality",
        "playback" to "Playback Control",
        "volume_label" to "Volume"
    )

    private val es = mapOf(
        // Navigation
        "player" to "Canción",
        "explorer" to "Explorar",
        "search" to "Buscar",
        "menu" to "Menú",

        // Player
        "now_playing" to "REPRODUCIENDO",
        "unknown_title" to "Título Desconocido",
        "unknown_artist" to "Artista Desconocido",
        "connecting" to "Conectando a foobar2000...",
        "no_track_playing" to "Nada Reproduciéndose",
        "up_next" to "A continuación:",
        "random_track" to "Pista Aleatoria 🔀",
        "hold_queue" to "Mantén pulsado para ver la cola",

        // Explorer
        "explore_library" to "Explorar Biblioteca",
        "all_albums" to "Todos los Álbumes",
        "artists" to "Artistas",
        "folders" to "Estructura de Carpetas",
        "artist_albums" to "Álbumes del Artista",
        "back" to "Atrás",
        "sync_library" to "Sincronizar Biblioteca",
        "deep_sync" to "Ajustes de Sincronización Profunda",
        "shuffle_artist" to "Aleatorio Artista",
        "change_layout" to "Cambiar Diseño",
        "layout_cols" to "Columnas",

        // Search
        "search_placeholder" to "Buscar canciones, artistas, álbumes...",
        "no_matches" to "No se encontraron coincidencias para",
        "search_desc" to "Busca en tu biblioteca local al instante",

        // Queue
        "songs_order" to "Orden de Canciones",
        "no_upcoming" to "No hay canciones en cola",
        "shuffle_mode" to "Modo Aleatorio",
        "shuffle_desc" to "Las siguientes pistas se seleccionarán al azar",
        "next_badge" to "SIGUIENTE",
        "cued_badge" to "EN COLA",

        // Album View
        "play" to "Reproducir",
        "shuffle" to "Aleatorio",
        "building" to "Cargando...",
        "offline_cache" to "Caché Offline",
        "disc" to "Disco",
        "track" to "canción",
        "tracks" to "canciones",
        "collections" to "Colecciones",
        "files_found" to "Archivos encontrados",

        // Deep Sync
        "deep_search_title" to "Búsqueda Profunda",
        "deep_search_help" to "Pega las rutas de las carpetas de tu música (una por línea):",
        "start_deep_scan" to "Iniciar Escaneo",
        "cancel" to "Cancelar",

        // Sorting
        "sort_by" to "Ordenar por:",
        "sort_name" to "Nombre (A-Z)",
        "sort_year" to "Año (Más nuevos)",
        "sort_artist" to "Artista (A-Z)",
        "sort_tracks" to "Tamaño (Nº Canciones)",
        "unknown_year" to "Año Desconocido",

        // Filters
        "filter_type" to "Filtrar:",
        "filter_all" to "Todo",
        "filter_albums" to "Álbumes",
        "filter_singles" to "Singles",

        // Settings
        "settings_title" to "Menú y Ajustes",
        "customization" to "Personalización",
        "adaptive_ui" to "Color de UI Adaptativo",
        "adaptive_ui_help" to "Extrae colores de acento de la portada del álbum actual.",
        "regional" to "Regional",
        "language" to "Idioma / Traducción",
        "language_help" to "Idioma de la interfaz.",
        "server_conn" to "Conexión al Servidor",
        "server_help" to "La app necesita conectarse a la API Beefweb de foobar2000.",
        "server_url" to "URL del Servidor",
        "connected" to "Conectado",
        "disconnected" to "Desconectado",
        "checking" to "Comprobando...",
        "save_settings" to "Guardar Ajustes",
        "auto_discover" to "Descubrir Servidor",
        "scanning" to "Escaneando...",
        "about" to "Acerca de",
        "premium_desc" to "Controlador premium de foobar2000 para Android y PWA.",
        "settings_saved" to "¡Ajustes guardados!",

        // Sync Status
        "starting_sync" to "Sincronizando...",
        "sync_failed" to "Error de Sincronización",
        "sync_error" to "Error:",
        "starting_deep_sync" to "Iniciando Escaneo Profundo...",
        "caching_artwork" to "Cacheando portadas...",
        "artwork_caching" to "Caché de portadas...",

        // Context Menu
        "play_next" to "Reproducir Siguiente",
        "add_to_queue" to "Añadir a la Cola",
        "play_shuffle" to "Reproducir Aleatorio",
        "menu_play_now" to "Reproducir Ahora",
        "menu_play_shuffled" to "Reproducir Aleatorio",
        "menu_add_shuffled" to "Añadir Aleatorio",
        "add_to_playlist" to "Añadir a Playlist",

        // Storage & Quality
        "storage_quality" to "Almacenamiento y Calidad",
        "artwork_quality_label" to "Calidad de Portadas",
        "quality_help" to "Elige la resolución de las portadas guardadas. Mayor resolución se ve mejor pero ocupa más espacio.",
        "clear_cache_prompt" to "Aplicar nuevos ajustes de calidad borrará tu caché actual de portadas. Requiere una sincronización nueva para surtir efecto.",
        "confirm_resync" to "Confirmar y Sincronizar Portadas",
        "quality_540" to "540p (Mínimo)",
        "quality_800" to "800p (Recomendado)",
        "quality_1080" to "1080p (Alto)",
        "quality_1200" to "1200p (Ultra)",
        "quality_max" to "Calidad Original",
        "playback" to "Control de Reproducción",
        "volume_label" to "Volumen"
    )

    fun get(key: String, lang: String): String {
        val dict = if (lang.equals("es", ignoreCase = true)) es else en
        return dict[key] ?: en[key] ?: key
    }
}

fun String.toSearchNormalized(): String {
    if (this.isEmpty()) return ""
    val normalized = java.text.Normalizer.normalize(this, java.text.Normalizer.Form.NFD)
    return Regex("\\p{InCombiningDiacriticalMarks}+").replace(normalized, "").lowercase()
}

