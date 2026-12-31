package eu.clearbudget.app.cloud

import android.Manifest.permission.ACCESS_NETWORK_STATE
import android.Manifest.permission.INTERNET
import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Offering a service without the permission would only bring errors, and the permission without a service is a broken promise. */
@RunWith(AndroidJUnit4::class)
class InternetTest {
    @Test fun theAppAsksForTheInternetOnlyWhenItOffersAService() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val asked = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().toSet()
        val offered = CloudConfig.REGISTERED.services.isNotEmpty()
        assertEquals(mapOf(INTERNET to offered, ACCESS_NETWORK_STATE to offered), listOf(INTERNET, ACCESS_NETWORK_STATE).associateWith { it in asked })
    }
}
