package me.lampu.lampcord.shared.notifications

actual object PackDownloadNotifier {
    actual fun showProgress(packId: String, title: String, text: String, done: Int, total: Int) {}
    actual fun showComplete(packId: String, title: String, text: String) {}
    actual fun showFailed(packId: String, title: String, text: String) {}
    actual fun cancel(packId: String) {}
}
