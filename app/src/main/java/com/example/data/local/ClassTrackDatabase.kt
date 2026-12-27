package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        AppConfigEntity::class,
        PendingSyncOpEntity::class,
        InstitutionEntity::class,
        UserEntity::class,
        DepartmentEntity::class,
        AcademicYearEntity::class,
        CourseEntity::class,
        BatchEntity::class,
        SubjectEntity::class,
        TeacherAssignmentEntity::class,
        StudentEntity::class,
        ExaminationEntity::class,
        MarkEntity::class,
        MarkAuditLogEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class ClassTrackDatabase : RoomDatabase() {
    abstract fun dao(): ClassTrackDao

    companion object {
        @Volatile
        private var INSTANCE: ClassTrackDatabase? = null

        fun getInstance(context: Context): ClassTrackDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ClassTrackDatabase::class.java,
                    "classtrack_local.db",
                ).fallbackToDestructiveMigration(false)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
