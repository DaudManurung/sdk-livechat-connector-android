# DolphinLiveChat : 3Dolphins Live Chat Connector

DolphinLiveChat is a android library for connecting to our [3Dolphins](https://3dolphins.ai) live chat for client, written in kotlin.

#### Version 1.x

- Java 11+ or Android API 26+ required.


## Getting started

### Setting up the dependency

Currently 3Dolphin Live Chat SDK requires **minimum Android API 26**. To integrate your app with 3Dolphin SDK, you can following this steps.

1. You need to import our library to your project.

- For easiest way and most commonly we used to do. you can assamble dolphin lib and get arr file. (In android studio: Gradle-> Expand dolphinlib-> build -> double click assemble)
- After build finish you will get aar location
- Copy/move arr file to "libs" folder of client app

2. You need to add some dependencies inside your app .gradle. Then, you need to synchronize to compile the 3Dolphin SDK for your app.

Example of putting prev step is to include DolphinLiveChat into your project by put it in libs/ folder for example, as a Gradle compile dependency:


```groovy
implementation(files("libs/dolphin-live-chat.aar"))
```

### Create Instance

You need to initiate your **server** **url, client id and client secret** for your chat app before carry out to authentication. This initialization only needs to be done once in the app lifecycle. Initialization can be implemented in the initial startup. Here is how you can do that:

```kotlin
package com.imi.dolphin.livechat.DolphinLiveChatFactory;

class MainActivity : ComponentActivity() {


    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        EventBus.getDefault().register(this)


        val dolphinLiveChat : DolphinLiveChat = DolphinLiveChatFactory.create()
        val dolphinCore : DolphinCore = DolphinCore(
            clientId = <CLIENT_ID>,
            clientSecret = <CLIENT_SECRET>,
            channelUrl = <CHANNEL_URL>
        )



        dolphinLiveChat.init(dolphinCore = dolphinCore)
    }
}
```

## Connect to Server

First, you must initialize the Dolphin Connector. Here is how you can do that:

```kotlin
 val dolphinProfile : DolphinProfile = DolphinProfile(
            username = <USERNAME>,
            email = <EMAIL>,
            phoneNumber = <PHONE>,
            uid = <UID>,
            customerId = null
        )

val dolphinLiveChatConnector : DolphinLiveChatConnector = dolphinLiveChat.getConnector(
            dolphinProfile = dolphinProfile
        )
```

where:

- DolphinProfile is the identity of the user who will chat. dolphinProfile contain:
    - username (String): name of the user
    - email(String): user email
    - phoneNumber(String): user phone number
    - customerId(String)
    - uid(String)
- If you have additional field that will send to server, you can put it in customVariables
    - customVariables (JsonArray). example:

    ```java
    JSONArray customVariables = new JSONArray();
    JSONObject field = new JSONObject();
    field.put("name", "Doni");
    customVariables.put(field);

    dolphinProfile.customVariableJsonArray = customVariables
    ```

After dolphin connector is successfully initiated. You can authenticate to the server by:

```kotlin
dolphinLiveChatConnector.connect(dolphinProfile)
```

## Event Handler

Dolphin Chat SDK is using [EventBus for](https://github.com/greenrobot/EventBus) broadcasting events to the entire applications. What you need to do is register the object which will receive event from EventBus. You can call it like this:

```java
EventBus.getDefault().register(this);
```

> You can put this code in onResume(), onCreate() or onStart() method

Once you don't need to listen to the event anymore, you have to unregister the receiver by calling this method:

```java
EventBus.getDefault().unregister(this);
```

> You can put this code in onDestroy() method

## Receiving Message

To receive messages, you can do this by:

```kotlin
@Subscribe
public void onReceiveMessage(ChatEvent chatEvent) {
    when (chatEvent.status) {
        ChatEvent.Status.INCOMING -> {
        // do something
        // chatEvent.chat get chat data
        // chatEvent.type get chat type
        }
        ChatEvent.Status.MESSAGE_READ -> {
        // do something
        // chatEvent.chat get chat data
        // chatEvent.type get chat type
        }

        ChatEvent.Status.MESSAGE_SENT -> {
        // do something
        // chatEvent.chat get chat data
        // chatEvent.type get chat type
        }

        ChatEvent.Status.MESSAGE_SEND_FAILED -> {
        // do something
        // chatEvent.status get chat status
        }

        ChatEvent.Status.AGENT_TYPING -> {
        // do something
        // chatEvent.chat get chat data
        // chatEvent.type get chat type
        }
        else -> return
    }
```

## Send Message

```java
DolphinConnect.getInstance().sendMessage("text message");
```

## Send Media Message

```java
DolphinConnect.getInstance().sendFile(file, DolphinChat.Type.IMAGE);
```

> There are 4 media type, that is: IMAGE, DOCUMENT, AUDIO and VIDEO


## Binaries

Binaries and dependency information for 3Dolphins

```xml
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.ktx)
    implementation(libs.converter.gson)
    implementation(libs.eventbus)
    implementation(libs.jackson.module.kotlin)
    implementation(libs.java.websocket)
    implementation(libs.logging.interceptor)
    implementation(libs.material)
    implementation(libs.okhttp)
    implementation(libs.retrofit)
    implementation(libs.rxandroid)
    implementation(libs.adapter.rxjava3)
    implementation(libs.rxjava3)
    implementation(libs.kotlin.reflect)
    implementation(libs.timber)

    testImplementation(libs.junit)
    testImplementation(libs.mockito.core)
    testImplementation(libs.mockito.kotlin)

    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
```

## Build

To build:

```
$ git clone ssh://git@jupiter.3dolphinsocial.com:2022/3dolphins/dolphin-sdk/imi-dolphin-livechat-kotlin.git
$ cd imi-dolphin-livechat-kotlin/
$ ./gradlew build
```

Further details on building can be found on the [Getting Started](https://github.com/ReactiveX/RxJava/wiki/Getting-Started) page of the wiki.

## Bugs and Feedback(3Dolphins Developer Only)

For bugs, questions and discussions please use the [GitLab Issues](https://jupiter.3dolphinsocial.com/3dolphins/dolphin-sdk/imi-dolphin-livechat-kotlin/issues).

 
## LICENSE

    Copyright (c) 2016-present, 3Dolphins Contributors.

    Licensed under the Apache License, Version 2.0 (the "License");
    you may not use this file except in compliance with the License.
    You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

    Unless required by applicable law or agreed to in writing, software
    distributed under the License is distributed on an "AS IS" BASIS,
    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
    See the License for the specific language governing permissions and
    limitations under the License.