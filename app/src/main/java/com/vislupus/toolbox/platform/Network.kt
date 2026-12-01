package com.vislupus.toolbox.platform

import android.Manifest
import android.annotation.TargetApi
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoWcdma
import android.telephony.TelephonyManager
import com.vislupus.toolbox.domain.SignalMath

/** What Android knows about the active internet connection, without sending any traffic. */
class ConnectionInfo(
    val transport: Int,
    /** Android has confirmed that this network reaches the internet. */
    val validated: Boolean,
    val metered: Boolean,
    /** "2G".."5G" for mobile data when it can be determined, otherwise empty. */
    val generation: String,
    /** Android's own bandwidth estimate in kbit/s; 0 when unknown. */
    val downKbps: Int,
    val upKbps: Int
) {
    companion object {
        const val NONE = 0
        const val WIFI = 1
        const val MOBILE = 2
        const val ETHERNET = 3
        const val OTHER = 4

        fun read(context: Context): ConnectionInfo {
            val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val caps: NetworkCapabilities? = try {
                manager.getNetworkCapabilities(manager.activeNetwork)
            } catch (e: SecurityException) {
                null
            }
            if (caps == null) return ConnectionInfo(NONE, false, false, "", 0, 0)
            val transport = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> WIFI
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> MOBILE
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> ETHERNET
                else -> OTHER
            }
            return ConnectionInfo(
                transport,
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
                !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED),
                if (transport == MOBILE) mobileGeneration(context) else "",
                caps.linkDownstreamBandwidthKbps,
                caps.linkUpstreamBandwidthKbps
            )
        }

        /**
         * Android 13+ tells the data network type to any app (READ_BASIC_PHONE_STATE is granted
         * at install). Older versions only reveal it through the cell list, which needs the
         * location permission; without it the generation stays unknown.
         */
        private fun mobileGeneration(context: Context): String {
            val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val known = SignalMath.generation(Api33Network.dataNetworkType(telephony))
                if (known.isNotEmpty()) return known
            }
            val located = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
            if (!located) return ""
            val cells = try {
                telephony.allCellInfo ?: emptyList()
            } catch (e: SecurityException) {
                emptyList()
            }
            val serving = cells.firstOrNull { it.isRegistered } ?: return ""
            return when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && Api29Network.isNr(serving) -> "5G"
                serving is CellInfoLte -> "4G"
                serving is CellInfoWcdma -> "3G"
                serving is CellInfoGsm -> "2G"
                else -> ""
            }
        }
    }
}

@TargetApi(29)
private object Api29Network {
    fun isNr(info: android.telephony.CellInfo): Boolean = info is android.telephony.CellInfoNr
}

@TargetApi(33)
private object Api33Network {
    fun dataNetworkType(telephony: TelephonyManager): Int =
        try {
            telephony.dataNetworkType
        } catch (e: SecurityException) {
            TelephonyManager.NETWORK_TYPE_UNKNOWN
        }
}
