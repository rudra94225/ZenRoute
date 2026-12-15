package com.zenroute.router

import android.app.Application
import com.zenroute.router.core.AppPrefs
import com.zenroute.router.core.ChatHistoryStore
import com.zenroute.router.core.ChatTaskManager
import com.zenroute.router.core.CooldownManager
import com.zenroute.router.core.DeviceTier
import com.zenroute.router.core.GraphicsTier
import com.zenroute.router.core.KeyVault
import com.zenroute.router.core.LocalProxyServer
import com.zenroute.router.core.ProviderRegistry
import com.zenroute.router.core.RouterEngine
import com.zenroute.router.core.SkillStore

class ZenRouteApp : Application() {

    lateinit var appPrefs: AppPrefs
        private set
    lateinit var keyVault: KeyVault
        private set
    lateinit var providerRegistry: ProviderRegistry
        private set
    lateinit var cooldownManager: CooldownManager
        private set
    lateinit var routerEngine: RouterEngine
        private set
    lateinit var proxyServer: LocalProxyServer
        private set
    lateinit var chatHistoryStore: ChatHistoryStore
        private set
    lateinit var chatTaskManager: ChatTaskManager
        private set
    lateinit var skillStore: SkillStore
        private set
    lateinit var graphicsTier: GraphicsTier
        private set

    override fun onCreate() {
        super.onCreate()
        graphicsTier = DeviceTier.resolve(this)
        appPrefs = AppPrefs(this)
        keyVault = KeyVault(this)
        providerRegistry = ProviderRegistry(appPrefs, keyVault)
        cooldownManager = CooldownManager(providerRegistry, keyVault)
        routerEngine = RouterEngine(appPrefs, keyVault, providerRegistry, cooldownManager)
        proxyServer = LocalProxyServer(routerEngine, keyVault)
        chatHistoryStore = ChatHistoryStore(this)
        chatTaskManager = ChatTaskManager(appPrefs, routerEngine, chatHistoryStore)
        skillStore = SkillStore(this)
    }
}
