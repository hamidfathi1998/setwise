# Backend domain boundary

`:backend:domain` is a pure Kotlin/JVM library for future business rules and domain
values governed by [the domain model](../../docs/domain-model.md). It has no Ktor,
transport, persistence, UI, locale or theme dependency. Values use canonical IDs,
units and UTC timestamps; presentation choices cannot change business decisions.

SW-017 establishes the Gradle boundary only. There are no placeholder entities,
repositories or implemented workout/account rules. Future behavior and its tests
belong here when their owning cards are implemented.
