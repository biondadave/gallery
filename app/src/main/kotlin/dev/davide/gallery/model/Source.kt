package dev.davide.gallery.model

/**
 * Where a file came from, as far as its folder can tell us.
 *
 * The premise of the app is "what landed on this phone", so the useful question about
 * any given picture is usually not what folder it is in but *what put it there* —
 * the camera, a chat app, a download. Those map onto paths well enough to guess.
 */
object Source {

    const val OTHER = "Other"

    /**
     * [relativePath] looks like `DCIM/Camera/` or
     * `Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/`.
     *
     * Order matters: screenshots live under DCIM on some phones and Pictures on others,
     * so they are claimed before the camera rule can take them.
     */
    fun classify(relativePath: String?, bucket: String?): String {
        val path = relativePath?.lowercase().orEmpty()
        return when {
            path.contains("com.whatsapp") || path.contains("/whatsapp") -> "WhatsApp"
            path.contains("org.telegram") || path.contains("telegram") -> "Telegram"
            path.contains("org.thoughtcrime") || path.contains("signal") -> "Signal"
            path.contains("screenshot") -> "Screenshots"
            path.contains("screenrecord") || path.contains("screen record") -> "Screen recordings"
            path.contains("instagram") -> "Instagram"
            path.startsWith("dcim/camera") -> "Camera"
            path.startsWith("download") -> "Downloads"
            path.contains("bluetooth") -> "Bluetooth"
            !bucket.isNullOrBlank() -> bucket
            path.isNotEmpty() -> path.trim('/').substringAfterLast('/').ifEmpty { OTHER }
            else -> OTHER
        }
    }
}
