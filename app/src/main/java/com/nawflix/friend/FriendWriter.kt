package com.nawflix.friend

import android.content.ContentValues
import android.graphics.Bitmap
import android.os.Build
import android.provider.MediaStore
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.*

@Composable
internal fun rememberCardWriter():suspend (ImageBitmap,String)->String {
    val context=LocalContext.current
    val resolver=context.contentResolver
    var request by remember{mutableStateOf<CompletableDeferred<Uri?>?>(null)}
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")){uri->
        request?.complete(uri)
    }
    return writer@{bitmap,name->
        val file="Lounge-$name.png"
        val modern=Build.VERSION.SDK_INT>=29
        val destination=if(Build.VERSION.SDK_INT>=29){
            withContext(Dispatchers.IO){
                val values=ContentValues().apply{
                    put(MediaStore.MediaColumns.DISPLAY_NAME,file)
                    put(MediaStore.MediaColumns.MIME_TYPE,"image/png")
                    put(MediaStore.MediaColumns.IS_PENDING,1)
                }
                checkNotNull(resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values))
            }
        }else{
            val target=CompletableDeferred<Uri?>()
            request=target
            launcher.launch(file)
            target.await()?:return@writer "Enregistrement annulé"
        }
        withContext(Dispatchers.IO){
            try{
                checkNotNull(resolver.openOutputStream(destination)).use{stream->
                    check(bitmap.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG,100,stream))
                }
                if(Build.VERSION.SDK_INT>=29)resolver.update(destination,ContentValues().apply{put(MediaStore.MediaColumns.IS_PENDING,0)},null,null)
                if(modern)"Image enregistrée dans Téléchargements" else "Image enregistrée"
            }catch(e:Exception){
                if(modern)resolver.delete(destination,null,null)
                throw e
            }
        }
    }
}
