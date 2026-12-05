<!--suppress HtmlDeprecatedAttribute -->
<div align="center">

![MavenCentral](https://img.shields.io/maven-central/v/it.vercruysse.lemmyapi/lemmy-api)
![badge][badge-js]
![badge][badge-jvm]
![badge][badge-android]
![badge][badge-linux]
![badge][badge-windows]
![badge][badge-mac]
![badge][badge-ios]
![badge][badge-watchos]
![example workflow](https://github.com//mv-gh/lemmybackwardsCompatibleAPi/actions/workflows/ci.yml/badge.svg)
[![License: MPL 2.0](https://img.shields.io/badge/License-MPL_2.0-blue.svg)](https://www.mozilla.org/en-US/MPL/2.0/)
![GitHub stars](https://img.shields.io/github/stars/mv-gh/lemmybackwardsCompatibleAPi?style=social)
</div>


# LemmyBackwardsCompatibleAPI


A **Kotlin Multiplatform** library that provides a single, unified API surface over multiple Lemmy server versions (0.18+, 0.19+, 1.0+). Consumers call one interface (`LemmyApiBaseController`) and receive unified ("uni") datatypes regardless of which Lemmy version the target instance is running.

Built with **Ktor** (HTTP), **kotlinx.serialization** (JSON), and targets JVM, Android, iOS, macOS, Linux, Windows, and JS.

## Usage

```kotlin
LemmyApiClient().use { client ->
    val api = client.connect(
        instance = LemmyInstance("voyager.lemmy.ml"),
        auth = LemmyAuth.Bearer(token),
    ).getOrThrow()

    val site = api.getSite().getOrThrow()

    // Some features are version dependent, so check support first.
    if (api.FF.instanceBlock()) {
        api.userBlockInstanceCommunities(...).getOrThrow()
    }

    // Enum entries can differ between API versions.
    api.getSupportedEntries<SortType>()
}
```

`LemmyApiBaseController` represents one instance, its resolved version, and its authentication. Change credentials explicitly after login or token refresh with `api.updateAuth(LemmyAuth.Bearer(token))`; use `api.clearAuth()` after logout.

You can also supply any Ktor `HttpClient`. Its engine and configuration are retained, while the library adds the plugins required for Lemmy requests:

```kotlin
val httpClient = HttpClient(OkHttp) {
    install(Logging)
}
val client = LemmyApiClient(
    httpClient = httpClient,
    options = LemmyApiOptions(
        requestTimeout = 20.seconds,
        maxRetries = 5,
        userAgent = "MyApp/1.0",
        versionPolicy = VersionPolicy.LatestKnownCompatible,
        onAuthRejected = { rejected -> if (rejected.token == currentToken) signOut() },
    ),
)
val api = client.connect(LemmyInstance("voyager.lemmy.ml")).getOrThrow()
```

Keep the client open while using controllers connected through it. A supplied `HttpClient` remains caller-owned and must be closed by the caller; when no client is supplied, `LemmyApiClient` owns and closes its default client.

Use `connectForVersion(LemmyInstance(...), LemmyVersion(...))` when the server version is already known.



## Installation

```kts
implementation("it.vercruysse.lemmyapi:lemmy-api:VERSION")
```

The library does not bundle a Ktor HTTP engine. If you use the no-argument `LemmyApiClient()` or `NodeInfoClient()`, add an [engine](https://ktor.io/docs/client-engines.html) for each platform you target, for example:

```kts
jvmMain.dependencies { implementation("io.ktor:ktor-client-okhttp:KTOR_VERSION") }
androidMain.dependencies { implementation("io.ktor:ktor-client-okhttp:KTOR_VERSION") }
appleMain.dependencies { implementation("io.ktor:ktor-client-darwin:KTOR_VERSION") }
linuxMain.dependencies { implementation("io.ktor:ktor-client-cio:KTOR_VERSION") }
mingwMain.dependencies { implementation("io.ktor:ktor-client-winhttp:KTOR_VERSION") }
jsMain.dependencies { implementation("io.ktor:ktor-client-js:KTOR_VERSION") }
```

Without an engine, the no-argument constructors throw at runtime. If you pass your own `HttpClient` everywhere, you don't need an extra dependency.

## Architecture

```
LemmyApiClient (options, optional caller-owned HttpClient)
  └─ connect / connectForVersion (typed instance, auth, version) → LemmyApiBaseController
        │
        └─ version-specific LemmyApiUniWrapper  (implements LemmyApiBaseController)
              ├─ LemmyApiController              (raw Ktor HTTP calls, version-specific datatypes)
              ├─ Transformer                     (maps version-specific ↔ unified datatypes)
              └─ MapperGenerator (interface)     (declares all toUni/fromUni signatures)
```


## Goals

The intention is to provide an easy-to-use API that supports a wide range of Lemmy instances.
The backwards compatibility is achieved by transforming the requests and responses to a "universal" type.
And by allowing you to check if a feature is supported by the instance. 
That way you can change the behavior of your app depending on the instance's version.

The endpoints match the latest Lemmy API as closely as possible, with the occasional compatibility field. So if you know the Lemmy API, you know this API. 

It is a non-goal to provide a stable API. The API can change with every iteration without warning nor deprecation.

## Extra features

- JVM datatypes implement `Serializable`
- Android datatypes implement `Parcelable` and `Serializable`


[badge-android]: http://img.shields.io/badge/-android-6EDB8D.svg?style=flat
[badge-jvm]: http://img.shields.io/badge/-jvm-DB413D.svg?style=flat
[badge-js]: http://img.shields.io/badge/-js-F8DB5D.svg?style=flat
[badge-linux]: http://img.shields.io/badge/-linux-2D3F6C.svg?style=flat
[badge-windows]: http://img.shields.io/badge/-windows-4D76CD.svg?style=flat
[badge-ios]: http://img.shields.io/badge/-ios-CDCDCD.svg?style=flat
[badge-mac]: http://img.shields.io/badge/-macos-111111.svg?style=flat
[badge-watchos]: http://img.shields.io/badge/-watchos-C0C0C0.svg?style=flat