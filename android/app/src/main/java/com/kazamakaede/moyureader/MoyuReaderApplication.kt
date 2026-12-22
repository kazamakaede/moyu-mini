package com.kazamakaede.moyureader

import android.app.Application
import com.kazamakaede.moyureader.data.ReaderRepository

class MoyuReaderApplication : Application() {
  val repository: ReaderRepository by lazy { ReaderRepository(this) }
}
