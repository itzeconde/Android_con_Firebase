package com.itze.android_firebase.utils

import android.content.Context
import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import com.itze.android_firebase.model.Note
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class FirestoreManager(context: Context) {

    private val firestore = FirebaseFirestore.getInstance()
    private val notesCollection = firestore.collection("notes")
    private val auth = AuthManager(context)

    // Se lee en cada llamada, así siempre es el usuario actual
    private val userId: String?
        get() = auth.getCurrentUser()?.uid

    suspend fun addNote(note: Note) {
        val uid = userId ?: return
        note.userId = uid
        notesCollection.add(note).await()
    }

    suspend fun updateNote(note: Note) {
        val noteId = note.id ?: return
        notesCollection.document(noteId).set(note).await()
    }

    suspend fun deleteNote(noteId: String) {
        if (noteId.isEmpty()) return
        notesCollection.document(noteId).delete().await()
    }

    fun getNotesFlow(): Flow<List<Note>> = callbackFlow {
        val uid = userId
        if (uid == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val subscription = notesCollection
            .whereEqualTo("userId", uid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.e("FirestoreManager", "Error al leer notas", error)
                    trySend(emptyList())
                    return@addSnapshotListener
                }
                val notes = snapshot?.documents?.mapNotNull { document ->
                    document.toObject(Note::class.java)?.apply { id = document.id }
                } ?: emptyList()
                trySend(notes.sortedBy { it.title.lowercase() })
            }

        awaitClose { subscription.remove() }
    }
}