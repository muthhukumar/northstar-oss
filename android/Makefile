PUBLISHER ?= $(HOME)/workspace/apk release manager/.venv/bin/apk-publisher

.PHONY: emu demo install test apk release publish tokens

emu:              ## Boot the shared emulator (Pixel_9_Pro) if it isn't running
	$(HOME)/workspace/scripts/android-emu

demo:             ## Install with in-memory sample data, beside the real app
	./gradlew :app:installDebug -PnoBump -Pbackend=demo

install:          ## Install the real build (signs in, syncs to Firebase)
	./gradlew :app:installDebug -PnoBump

test:             ## Unit tests (model, parser, domain rules)
	./gradlew test -PnoBump

tokens:           ## Regenerate NorthstarTokens.kt and shared/tokens/tokens.css
	node ../tools/tokens/build.mjs

apk:              ## Debug APK
	./gradlew :app:assembleDebug -PnoBump

release:          ## Signed release APK (bumps version.properties)
	./gradlew :app:assembleRelease

publish:          ## Build and upload to the Sefira server on :8095 (install via Sefira, Releases)
	"$(PUBLISHER)" build-and-publish --release-notes "$(NOTES)"
