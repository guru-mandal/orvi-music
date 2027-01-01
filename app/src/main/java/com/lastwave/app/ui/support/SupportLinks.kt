package com.lastwave.app.ui.support

import androidx.annotation.StringRes
import com.lastwave.app.R

internal object SupportLinks {
    const val GITHUB_REPO_URL = "https://github.com/guru-mandal/orvi-music"
    const val BUY_ME_A_COFFEE_URL = ""

    data class CryptoNetwork(@param:StringRes val network: Int, val address: String)

    val usdtNetworks = emptyList<CryptoNetwork>()
}
