# Account restrictions in Battly Mobile

Battly checks general account restrictions separately from Battly Worlds permissions.
A voice restriction disconnects the call, not the player. A hosting restriction closes
the shared room and disconnects its guests. A general restriction blocks access and
pauses gameplay without killing the JVM or deleting a world.

## Device identity

After consent, Mobile sends a hash of the app-scoped Android ID with its requests.
It does not read an IMEI or a serial number. The identifier depends on the device,
Android user and signing key. It is not hardware attestation. See the Android
[ANDROID_ID reference](https://developer.android.com/reference/android/provider/Settings.Secure#ANDROID_ID).

## Updating a running game

Push notifications ask the client to recheck access. They do not determine the
result. The game process checks independently of the launcher so a stale preference
cache cannot override a server decision. It also checks on reconnect and periodically
while in the foreground.

On disconnect, the client invalidates pending checks for the old room. If the
network goes down, a previously confirmed restriction stays in effect until the
server clears it. An outage alone does not impose a new restriction.
