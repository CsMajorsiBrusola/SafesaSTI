package com.safesasti.app.data;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;
import com.google.android.gms.tasks.Task;

public class SchoolDirectoryRepository {

    private final FirebaseFirestore db;

    public SchoolDirectoryRepository() {
        db = FirebaseFirestore.getInstance();
    }

    public Task<DocumentSnapshot> findById(
            String identificationNumber) {

        return db.collection("schoolDirectory")
                .document(identificationNumber)
                .get(Source.SERVER);
    }
}