package com.nawflix.friend

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.nuvio.tv.core.qr.QrCodeGenerator

@Composable
internal fun GoogleAccessLink(url:String) {
    val bitmap=remember(url){QrCodeGenerator.generate(url,600,5).asImageBitmap()}
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(22.dp)){
        Image(bitmap,"Scanner pour se connecter à Lounge",Modifier.size(184.dp))
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Label("Scanne ce code avec ton téléphone.",18,pink,true)
            Label("Choisis ton compte Google. Compare ensuite les deux codes avant de valider avec la télécommande.")
            Label("Garde le QR code pour toi.",14)
        }
    }
}
