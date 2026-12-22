package ir.carunit.invoicesms

import android.app.Application
import ir.carunit.invoicesms.data.AppDatabase

class InvoiceSmsApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppDatabase.get(this)
    }
}
