# FreeSail's own R8 rules, on top of proguard-android-optimize.txt and the rules
# inside each library (Compose, lifecycle, kotlinx.serialization, coroutines,
# OkHttp and Coil all ship theirs).
#
# Almost empty on purpose. What was checked:
# - Application, activity and receiver: kept by the rules made from the manifest.
# - JSON models: the serialization plugin writes their serializers at build time,
#   with field and enum names as text, so renaming a class doesn't change the JSON
#   we send, read or store.
# - View models are created through lifecycle's own rules; the app itself uses no
#   reflection (Class.forName, kotlin-reflect, resources looked up by name).
# - Line numbers: R8 writes them to the mapping file (docs/runbooks/release-mapping.md).
#
# Add a rule only for a failure seen in a minified build: the narrowest one that
# fixes it, with a line saying why.

# Shizuku creates this class by its name, in a process of its own (decision 0038).
-keep class app.freesail.tv.install.ShellInstaller { public <init>(); }
