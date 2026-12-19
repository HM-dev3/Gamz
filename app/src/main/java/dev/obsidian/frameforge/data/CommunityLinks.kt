package dev.obsidian.frameforge.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast

object CommunityLinks {

    const val GITHUB_REPO = "https://github.com/HM-dev3/Gamz"
    const val GITHUB_RELEASES = "https://github.com/HM-dev3/Gamz/releases"
    const val GITHUB_NEW_ISSUE = "https://github.com/HM-dev3/Gamz/issues/new/choose"
    const val BUY_ME_A_COFFEE = "https://buymeacoffee.com/Lite.Wallpaper"
    const val WEBSITE = "https://hasibm.com"
    const val GITHUB_PROFILE = "https://github.com/HM-dev3"
    const val INSTAGRAM = "https://www.instagram.com/hasib_on_/"
    const val TIKTOK = "https://www.tiktok.com/@hasib_on"
    const val X = "https://x.com/hasib_on"
    const val FACEBOOK = "https://www.facebook.com/share/19vHjuY2Ys/"

    fun open(context: Context, url: String) {
        if (url.isBlank()) {
            return
        }
        val started = runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.isSuccess
        if (!started) {
            runCatching {
                Toast.makeText(context, "No app available to open this link", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
