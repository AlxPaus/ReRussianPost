package ru.posttrack.identity


interface UserRepository {
    fun findById(id: UserId): User?
}
