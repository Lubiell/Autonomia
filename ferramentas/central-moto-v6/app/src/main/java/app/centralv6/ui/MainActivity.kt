package app.centralv6.ui

import android.content.Intent
import android.os.Bundle
import android.provider.ContactsContract
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableIntStateOf
import app.centralv6.calls.Contact
import app.centralv6.central
import app.centralv6.core.EventLog
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    /** Aumenta a cada volta para a tela, para reler permissões. */
    private val resumeTick = mutableIntStateOf(0)
    private val pickedContact = MutableStateFlow<Contact?>(null)

    private val askPermissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        central.headset.connectProxies()
        central.headset.refresh()
        resumeTick.intValue++
    }

    private val pickContact = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val uri = res.data?.data ?: return@registerForActivityResult
        val proj = arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER)
        runCatching {
            contentResolver.query(uri, proj, null, null, null)?.use { c ->
                if (c.moveToFirst()) pickedContact.value = Contact(c.getString(0) ?: "", c.getString(1) ?: "")
            }
        }.onFailure { EventLog.add("Erro ao ler contato escolhido: ${it.message}") }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CentralTheme {
                Dashboard(
                    resumeTick = resumeTick.intValue,
                    pickedContact = pickedContact,
                    onRequestPermissions = { perms -> askPermissions.launch(perms) },
                    onPickContact = { pickContact.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)) },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        central.headset.connectProxies()
        central.headset.refresh()
        central.media.start()
        resumeTick.intValue++
    }
}
