package app.bettercast.ui

import app.bettercast.media.SharedItem

/**
 * The direct streaming URL of one shared file, built from the running server's own address
 * ([app.bettercast.service.CastState.httpUrl]) plus the same [SharedItem.path] the media server
 * routes and advertises in its UPnP listing. Null when the server is not running: there is no
 * address to give out, and no placeholder is ever invented.
 */
internal fun directMediaUrl(serverUrl: String?, item: SharedItem): String? =
    serverUrl?.trimEnd('/')?.plus(item.path)
