package app.otonaru.android

import android.app.Application
import android.os.Environment
import app.otonaru.shared.Library

class OtonaruApplication : Application() {
    // Activity が作り直されてもダウンロードキューが生き続けるようプロセス単位で持つ
    val library: Library by lazy {
        Library((getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: filesDir).absolutePath)
    }
}
