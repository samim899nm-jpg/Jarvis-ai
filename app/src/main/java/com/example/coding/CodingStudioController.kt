package com.example.coding

import com.example.data.local.CodingProjectDao
import com.example.data.local.CodingProjectEntity
import com.example.data.local.ProjectFileEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class CodingStudioController(
    private val dao: CodingProjectDao,
    private val scope: CoroutineScope
) {
    val projects: StateFlow<List<CodingProjectEntity>> = dao.observeProjects()
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedProjectId = MutableStateFlow(0L)
    val selectedProjectId: StateFlow<Long> = _selectedProjectId.asStateFlow()

    private val _selectedFileId = MutableStateFlow(0L)
    val selectedFileId: StateFlow<Long> = _selectedFileId.asStateFlow()

    val projectFiles: StateFlow<List<ProjectFileEntity>> = _selectedProjectId
        .flatMapLatest { pid ->
            if (pid <= 0L) flowOf(emptyList()) else dao.observeFiles(pid)
        }
        .stateIn(scope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        scope.launch(Dispatchers.IO) {
            dao.observeProjects().collect { list ->
                if (list.isEmpty()) {
                    val newProjId = dao.upsertProject(
                        CodingProjectEntity(
                            name = "JARVIS Core Workspace",
                            description = "Starter Android & Web multi-language workspace"
                        )
                    )
                    val ktId = dao.upsertFile(
                        ProjectFileEntity(
                            projectId = newProjId,
                            fileName = "JarvisModule.kt",
                            languageId = StudioLanguage.KOTLIN.id,
                            content = StudioLanguage.KOTLIN.starterCode
                        )
                    )
                    dao.upsertFile(
                        ProjectFileEntity(
                            projectId = newProjId,
                            fileName = "hud_preview.html",
                            languageId = StudioLanguage.HTML.id,
                            content = StudioLanguage.HTML.starterCode
                        )
                    )
                    _selectedProjectId.value = newProjId
                    _selectedFileId.value = ktId
                } else if (_selectedProjectId.value <= 0L || list.none { it.id == _selectedProjectId.value }) {
                    val firstId = list.first().id
                    _selectedProjectId.value = firstId
                    val files = dao.getFilesSnapshot(firstId)
                    _selectedFileId.value = files.firstOrNull()?.id ?: 0L
                }
            }
        }
    }

    fun selectProject(projectId: Long) {
        _selectedProjectId.value = projectId
        scope.launch(Dispatchers.IO) {
            val files = dao.getFilesSnapshot(projectId)
            _selectedFileId.value = files.firstOrNull()?.id ?: 0L
        }
    }

    fun selectFile(fileId: Long) {
        _selectedFileId.value = fileId
    }

    fun createProject(name: String, desc: String) {
        scope.launch(Dispatchers.IO) {
            val pid = dao.upsertProject(CodingProjectEntity(name = name, description = desc))
            val fid = dao.upsertFile(
                ProjectFileEntity(
                    projectId = pid,
                    fileName = "Main.kt",
                    languageId = StudioLanguage.KOTLIN.id,
                    content = StudioLanguage.KOTLIN.starterCode
                )
            )
            _selectedProjectId.value = pid
            _selectedFileId.value = fid
        }
    }

    fun createFile(fileName: String, language: StudioLanguage) {
        val pid = _selectedProjectId.value
        if (pid <= 0L) return
        scope.launch(Dispatchers.IO) {
            val fid = dao.upsertFile(
                ProjectFileEntity(
                    projectId = pid,
                    fileName = fileName,
                    languageId = language.id,
                    content = language.starterCode
                )
            )
            _selectedFileId.value = fid
        }
    }

    fun updateFileContent(fileId: Long, newContent: String, saveHistory: Boolean) {
        scope.launch(Dispatchers.IO) {
            val current = projectFiles.value.firstOrNull { it.id == fileId } ?: return@launch
            val prev = if (saveHistory && current.content != newContent) current.content else current.previousContent
            dao.upsertFile(
                current.copy(
                    content = newContent,
                    previousContent = prev,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun undoFile(fileId: Long) {
        scope.launch(Dispatchers.IO) {
            val current = projectFiles.value.firstOrNull { it.id == fileId } ?: return@launch
            if (current.previousContent.isNotBlank()) {
                dao.upsertFile(
                    current.copy(
                        content = current.previousContent,
                        previousContent = current.content,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    fun deleteFile(fileId: Long) {
        scope.launch(Dispatchers.IO) {
            dao.deleteFile(fileId)
            val remaining = dao.getFilesSnapshot(_selectedProjectId.value)
            _selectedFileId.value = remaining.firstOrNull()?.id ?: 0L
        }
    }
}
