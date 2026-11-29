package com.example.smarttextbook

import android.app.Application
import android.content.Context
import com.example.smarttextbook.data.AuthRepository
import com.example.smarttextbook.data.CatalogRepository
import com.example.smarttextbook.data.CatalogUpdater
import com.example.smarttextbook.data.SettingsRepository
import com.example.smarttextbook.data.SmartEduApi
import com.example.smarttextbook.download.DownloadManager

/**
 * 应用入口：在这里集中创建单例依赖，避免到处传 Context。
 */
class SmartTextbookApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val settings = SettingsRepository(appContext)
    val auth = AuthRepository(appContext)
    val catalog = CatalogRepository(appContext)
    val catalogUpdater = CatalogUpdater(catalog)
    val api = SmartEduApi()
    val downloads = DownloadManager(appContext, api, settings, auth)
}
