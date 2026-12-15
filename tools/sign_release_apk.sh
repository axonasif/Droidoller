#!/usr/bin/env bash
set -euo pipefail

if [[ $# != 5 || ! $1 =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
    echo "Usage: $0 vX.Y.Z unsigned.apk output-directory keystore password-file" >&2
    exit 2
fi

tag=$1
unsigned_apk=$2
output_dir=$3
keystore=$4
password_file=$5
build_tools="${ANDROID_HOME:?Set ANDROID_HOME to the Android SDK}/build-tools/37.0.0"
expected_cert=e89a0b9138fad228da2531d6e402b3e568da976c50bc4e40156695ffbb2ceaf0

if ! keystore_cert=$(keytool -exportcert -storetype PKCS12 -keystore "$keystore" \
    -storepass:file "$password_file" -alias droidoller-release | sha256sum | awk '{print $1}'); then
    echo 'Check that the signing secrets contain the base64 PKCS#12 file and its password, and that the key alias is droidoller-release.' >&2
    exit 1
fi
if [[ $keystore_cert != "$expected_cert" ]]; then
    echo 'The keystore entry does not match the Droidoller release certificate.' >&2
    exit 1
fi

badging=$("$build_tools/aapt2" dump badging "$unsigned_apk")
if [[ $badging != *"package: name='dev.droidoller' versionCode='"* || $badging != *" versionName='${tag#v}' "* ]]; then
    echo "APK package or version does not match Droidoller $tag." >&2
    exit 1
fi

mkdir -p "$output_dir"
temp_dir=$(mktemp -d "$output_dir/.signing.XXXXXX")
trap 'rm -rf -- "$temp_dir"' EXIT
apk="Droidoller-${tag#v}-release.apk"
"$build_tools/zipalign" -c -P 16 4 "$unsigned_apk"
"$build_tools/apksigner" sign --ks "$keystore" --ks-type PKCS12 --ks-key-alias droidoller-release \
    --ks-pass "file:$password_file" --v4-signing-enabled false --out "$temp_dir/$apk" "$unsigned_apk"
certificate=$("$build_tools/apksigner" verify --print-certs "$temp_dir/$apk" | awk '/certificate SHA-256 digest:/ {print $NF}')
if [[ $certificate != "$expected_cert" ]]; then
    echo "APK signer does not match the Droidoller release certificate." >&2
    exit 1
fi

( cd "$temp_dir" && sha256sum "$apk" > "$apk.sha256" )
mv -- "$temp_dir/$apk" "$temp_dir/$apk.sha256" "$output_dir/"
