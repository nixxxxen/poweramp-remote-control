# Third-party notices

Poweramp Remote is distributed under the MIT License except for the specifically identified
Poweramp API-derived portions below. The applications also include third-party libraries under
their respective licenses.

Distributors should provide this file and the complete `licenses/` directory (also supplied as `licenses.zip`) with the APKs.

## Poweramp public Intent and ContentProvider APIs

Portions of `app/src/main/java/dev/powerampremote/server/PowerampContract.java` and
`app/src/main/java/dev/powerampremote/server/PowerampLibraryContract.java` are derived and modified
from
[`PowerampAPI.java`](https://github.com/maxmpz/powerampapi/blob/master/poweramp_api_lib/src/main/java/com/maxmpz/poweramp/player/PowerampAPI.java)
and
[`TableDefs.kt`](https://github.com/maxmpz/powerampapi/blob/master/poweramp_api_lib/src/main/java/com/maxmpz/poweramp/player/TableDefs.kt).
Those portions are covered by the following upstream terms, not by the repository's MIT License:

> Copyright (C) 2011-2026 Maksim Petrov
>
> Redistribution and use in source and binary forms, with or without modification, are permitted
> for the widgets, plugins, applications and other software which communicate with Poweramp
> application on Android platform.
>
> THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS ``AS IS'' AND ANY EXPRESS OR
> IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND
> FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE FOUNDATION OR CONTRIBUTORS
> BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
> (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA,
> OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN
> CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF
> THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.

Poweramp and Max MP do not sponsor or endorse Poweramp Remote.

## Apache License 2.0 components

The Server and Phone Client include the following direct runtime dependencies:

- AndroidX Activity and Activity Compose 1.13.0 (Phone presentation);
- AndroidX Compose UI, Animation and Foundation 1.9.4 (Phone presentation);
- AndroidX Compose Material3 1.4.0 (Phone presentation);
- AndroidX Lifecycle Runtime Compose and ViewModel 2.9.4 (Phone presentation);
- AndroidX Media3 Common, Session, Decoder, Container and Extractor 1.10.1;
- mp4parser isoparser 1.9.56 (Server lyrics atom framing);
- Gagravarr VorbisJava Core 0.8 (Server Ogg packet framing);
- Accompanist Lyrics Core 0.5.1 (Server Enhanced LRC parsing);
- JourneyApps ZXing Android Embedded 4.3.0;
- ZXing Core 3.5.4.

Their resolved runtime graphs also include AndroidX annotation, arch, collection, Compose runtime
annotation, concurrent, core, ExifInterface, interpolator, lifecycle, media, Media3 datasource and
database, NavigationEvent, ProfileInstaller, SavedState, Startup, Tracing, and
VersionedParcelable components; Kotlin standard library 2.3.0 (Server) / 2.2.21 (Phone);
kotlinx.serialization core/JSON 1.10.0 (Server); kotlinx.coroutines 1.9.0; JetBrains annotations 13.0 (Server) / 23.0.0 (Phone); Guava 33.3.1-android
and failureaccess 1.0.2; and JSpecify 1.0.0.

These components are licensed under the Apache License 2.0. The repository also distributes the
Apache-licensed Gradle wrapper. A complete copy of the license is in
[`licenses/Apache-2.0.txt`](licenses/Apache-2.0.txt).

Project license sources:

- [AndroidX and Media3](https://source.android.com/docs/setup/about/licenses)
- [JourneyApps ZXing Android Embedded](https://github.com/journeyapps/zxing-android-embedded/blob/master/LICENSE)
- [ZXing](https://github.com/zxing/zxing/blob/master/LICENSE)
- [Kotlin](https://github.com/JetBrains/kotlin/blob/v2.2.21/license/LICENSE.txt)
- [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines/blob/1.9.0/LICENSE.txt)
- [Guava](https://github.com/google/guava/blob/v33.3.1/LICENSE)
- [JSpecify](https://github.com/jspecify/jspecify/blob/v1.0.0/LICENSE)
- [JetBrains annotations](https://github.com/JetBrains/java-annotations/blob/23.0.0/LICENSE.txt)
- [Gradle](https://github.com/gradle/gradle/blob/master/LICENSE)
- [mp4parser](https://github.com/sannies/mp4parser) — Apache-2.0, unmodified Maven artifact
  `org.mp4parser:isoparser:1.9.56`. The upstream
  [`NOTICE`](licenses/mp4parser-NOTICE.txt) is retained with CoreMedia, castLabs, Sebastian Annies,
  Apache Software Foundation and Stanislav Vitvitskiy attributions. Its H.264 parsing code is
  MIT-licensed; the permission/warranty terms in the MIT section below apply to that portion too.
- [Accompanist Lyrics Core](https://github.com/6xingyv/accompanist-lyrics-core) — Apache-2.0,
  unmodified Maven artifact `com.mocharealm.accompanist:lyrics-core-jvm:0.5.1`.
- [kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization/tree/v1.10.0) — Apache-2.0.
- [Kotlin standard library 2.3.0](https://github.com/JetBrains/kotlin/tree/v2.3.0/license) — upstream notices.
- [VorbisJava](https://github.com/Gagravarr/VorbisJava) — Apache-2.0, unmodified Maven artifact
  `org.gagravarr:vorbis-java-core:0.8`.

## Mozilla charset detector (Server)

`com.github.albfernandez:juniversalchardet:2.5.0` is included unmodified under the Mozilla Public
License 1.1 option of its MPL-1.1/GPL-2.0/LGPL-2.1 tri-license. Complete license:
[`licenses/MPL-1.1.txt`](licenses/MPL-1.1.txt).
Original Mozilla Universal charset detector code: Netscape Communications Corporation, copyright
2001; contributors include Shy Shalom, Kohei TAKETA (Java port), and Alb Fernandez.
[Project](https://github.com/albfernandez/juniversalchardet);
[corresponding versioned source](https://repo.maven.apache.org/maven2/com/github/albfernandez/juniversalchardet/2.5.0/juniversalchardet-2.5.0-sources.jar).

## AspectJ runtime (Server, mp4parser dependency)

`org.aspectj:aspectjrt:1.9.7` is included unmodified under Eclipse Public License 2.0, as declared
by that artifact's POM. Complete license: [`licenses/EPL-2.0.txt`](licenses/EPL-2.0.txt).
[Exact upstream source](https://github.com/eclipse-aspectj/aspectj/tree/V1_9_7);
[corresponding Maven source](https://repo.maven.apache.org/maven2/org/aspectj/aspectjrt/1.9.7/aspectjrt-1.9.7-sources.jar).
No AspectJ compiler or build-time weaving is added to Poweramp Remote.

## SLF4J (Server, metadata library diagnostics)

`org.slf4j:slf4j-api:2.0.17` and `org.slf4j:slf4j-nop:2.0.17` are included unmodified under MIT.
The no-operation provider prevents metadata-library diagnostic output.
[Source/license](https://github.com/qos-ch/slf4j/tree/v_2.0.17).

Copyright (c) 2004-2022 QOS.ch Sarl (Switzerland). All rights reserved.

Permission is hereby granted, free of charge, to any person obtaining a copy of this software and
associated documentation files (the "Software"), to deal in the Software without restriction,
including without limitation the rights to use, copy, modify, merge, publish, distribute,
sublicense, and/or sell copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all copies or
substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT
NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM,
DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

## Notices carried by Kotlin standard library (Phone)

Parts of Kotlin's collections are derived from GWT, Copyright 2007-2008 Google Inc. Parts of its
unsigned-number implementation are derived from Guava's `UnsignedLongs`, Copyright 2011 The Guava
Authors. Both are covered by the Apache License 2.0 above. The version-specific Kotlin attribution
manifest is available in the
[`Kotlin 2.2.21 license directory`](https://github.com/JetBrains/kotlin/blob/v2.2.21/license/README.md).

Kotlin time code includes work from ThreeTenBP under this BSD 3-Clause license:

> Copyright (c) 2007-present, Stephen Colebourne & Michael Nascimento Santos. All rights reserved.
>
> Redistribution and use in source and binary forms, with or without modification, are permitted
> provided that the following conditions are met:
>
> - Redistributions of source code must retain the above copyright notice, this list of
>   conditions and the following disclaimer.
> - Redistributions in binary form must reproduce the above copyright notice, this list of
>   conditions and the following disclaimer in the documentation and/or other materials provided
>   with the distribution.
> - Neither the name of JSR-310 nor the names of its contributors may be used to endorse or promote
>   products derived from this software without specific prior written permission.
>
> THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY EXPRESS OR
> IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND
> FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER OR
> CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL
> DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE,
> DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER
> IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT
> OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.

Kotlin's JVM math implementation includes code derived from Boost special math functions,
Copyright Eric Ford and Hubert Holin 2001, under these terms:

> Boost Software License - Version 1.0 - August 17th, 2003
>
> Permission is hereby granted, free of charge, to any person or organization obtaining a copy of
> the software and accompanying documentation covered by this license (the "Software") to use,
> reproduce, display, distribute, execute, and transmit the Software, and to prepare derivative
> works of the Software, and to permit third-parties to whom the Software is furnished to do so,
> all subject to the following:
>
> The copyright notices in the Software and this entire statement, including the above license
> grant, this restriction and the following disclaimer, must be included in all copies of the
> Software, in whole or in part, and all derivative works of the Software, unless such copies or
> derivative works are solely in the form of machine-executable object code generated by a source
> language processor.
>
> THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT
> NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE, TITLE AND
> NON-INFRINGEMENT. IN NO EVENT SHALL THE COPYRIGHT HOLDERS OR ANYONE DISTRIBUTING THE SOFTWARE BE
> LIABLE FOR ANY DAMAGES OR OTHER LIABILITY, WHETHER IN CONTRACT, TORT OR OTHERWISE, ARISING FROM,
> OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.

## Development and test-only dependencies

The following dependencies are used to build or test the project and are not bundled into the
runtime APKs:

- JUnit 4.13.2 — [Eclipse Public License 1.0](https://github.com/junit-team/junit4/blob/r4.13.2/LICENSE-junit.txt);
- Hamcrest Core 1.3 — [BSD 3-Clause](https://github.com/hamcrest/JavaHamcrest/blob/hamcrest-1.3/LICENSE.txt);
- JSON-java 20240303 — [public-domain dedication](https://github.com/stleary/JSON-java/blob/20240303/LICENSE);
- Android Gradle Plugin and Android SDK build tools — Android/Open Source Project license terms.

The presence of a project name or link above does not imply endorsement of Poweramp Remote.
