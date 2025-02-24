package com.imi.dolphin.livechat.app

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.imi.dolphin.livechat.DolphinLiveChat
import com.imi.dolphin.livechat.DolphinLiveChatConnector
import com.imi.dolphin.livechat.DolphinLiveChatFactory
import com.imi.dolphin.livechat.data.DolphinCore
import com.imi.dolphin.livechat.data.DolphinProfile
import com.imi.dolphin.livechat.internal.chat.data.DolphinConnectEvent
import org.greenrobot.eventbus.EventBus
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode

class MainActivity : ComponentActivity() {


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        EventBus.getDefault().register(this)


        val dolphinLiveChat : DolphinLiveChat = DolphinLiveChatFactory.create()
        val dolphinCore : DolphinCore = DolphinCore(
            clientId = "a7ca90255c82b815cc1376a42b6fa115",
            clientSecret = "a1d6d50e432178d1f3e43a916622c7a7",
            channelUrl = "https://adapter.3dolphins.ai:31356"
        )



        dolphinLiveChat.init(dolphinCore = dolphinCore)


        val dolphinProfile : DolphinProfile = DolphinProfile(
            username = "Surya",
            email = "surya@mail.com",
            phoneNumber = "6281313403220",
            uid = "6ca09fbdcf784efab168c796dbf3115b",
            customerId = ""
        )


        val dolphinLiveChatConnector : DolphinLiveChatConnector = dolphinLiveChat.getConnector(
            dolphinProfile = dolphinProfile
        )

        dolphinLiveChatConnector.connect(dolphinProfile)



        setContent {
            MaterialTheme {
                Surface (color = MaterialTheme.colorScheme.background) {
                    MyButton(dolphinLiveChatConnector, dolphinProfile)
                }
            }
        }
    }

    @Subscribe(threadMode = ThreadMode.MAIN)
    fun onMessageEvent(event: DolphinConnectEvent) {
        Log.d("EventBus", "Received event: ${event.message}")
    }


    @Composable
    fun MyButton(dolphinLiveChatConnector: DolphinLiveChatConnector, dolphinProfile: DolphinProfile) {
        Column (
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val context = LocalContext.current

            Button(
                onClick = {
                    dolphinLiveChatConnector.connect(dolphinProfile)

                },
                modifier = Modifier.padding(16.dp),
                enabled = true,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    contentColor = Color.Green,
                    containerColor = Color.Black
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 10.dp),
                border = BorderStroke(width = 2.dp, brush = SolidColor(Color.Green)),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    top = 12.dp,
                    end = 20.dp,
                    bottom = 12.dp
                ),
                interactionSource = remember { MutableInteractionSource() }
            ) {
                Text(
                    text = "Connect",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Italic,
                    fontFamily = FontFamily.Serif
                )
            }
        }

    }
}

