package me.lampu.lampcord.shared.notifications

expect object PackDownloadNotifier {
    fun showProgress(packId: String, title: String, text: String, done: Int, total: Int)
    fun showComplete(packId: String, title: String, text: String)
    fun showFailed(packId: String, title: String, text: String)
    fun cancel(packId: String)
}
