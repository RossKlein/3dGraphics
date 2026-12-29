# Libraries that come with the project

Ready-made, not built here.

| What | Files | From |
|---|---|---|
| Jolt Physics 8.1.0 for Java (jolt-jni) | `lib/jolt-jni-Windows64-8.1.0.jar`, `natives/joltjni.dll` | Maven Central, `com.github.stephengold:jolt-jni-Windows64:8.1.0`; the DLL is out of its `ReleaseDp` jar |

- `Dp` means positions in double precision, for a large world.
- SHA-1 of the jar `442787c6cf5e7126703b462d94d43c454e551d60`, of the DLL `0fa8853e758079abae86d62fbbea6c218d6ce3ed`.
- MIT licence: [jolt-jni](https://github.com/stephengold/jolt-jni), [Jolt Physics](https://github.com/jrouwe/JoltPhysics).
- For another version replace both files together and change its name in `.idea/libraries/jolt.xml` and `.classpath`.
