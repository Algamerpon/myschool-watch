package ru.mojashkola.watch

import android.app.Application
import ru.mojashkola.watch.collect.Diagnostics
import ru.mojashkola.watch.data.SchoolStore

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        SchoolStore.init(this)
        Diagnostics.attach(this)
    }
}
