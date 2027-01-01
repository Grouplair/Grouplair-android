# libsession-util-android 1.1.0-58-gc5c6c89-gl1

Grouplair's build of https://github.com/session-foundation/libsession-util-android at commit c5c6c89, with the two patches in this folder.
The result is in `third_party/maven`.

To build it yourself (NDK 28.2.13676358, CMake 3.31.6, JDK 21):

1. Clone the repository with its submodules and check out c5c6c89.
2. Apply `libsession-util.patch` in `libsession-util`.
3. Apply `oxen-encoding.patch` in both copies of oxen-encoding, under `libsession-util/external/session-router/external`:
   `oxen-mq/oxen-encoding` and `oxen-libquic/external/oxen-encoding`.
4. Run `VERSION=1.1.0-58-gc5c6c89-gl1 ./gradlew :libsession-util-android:publishReleasePublicationToMavenLocal`.
