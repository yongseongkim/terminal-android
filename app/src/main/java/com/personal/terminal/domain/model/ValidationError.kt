package com.personal.terminal.domain.model

/**
 * 시스템 경계에서 원시 입력을 도메인 타입으로 파싱할 때 발생하는 타입 오류다.
 */
sealed interface ValidationError {
    data object BlankHostname : ValidationError
    data object BlankUsername : ValidationError
    data class InvalidPort(val value: Int) : ValidationError
    data class InvalidQuickConnect(val raw: String) : ValidationError
    data object BlankStartupCommand : ValidationError
    data class InvalidKeyChord(val raw: String) : ValidationError
    data object BlankExtraKeyLabel : ValidationError
    data object BlankLiteralText : ValidationError
    data object BlankSnippetLabel : ValidationError
    data object BlankSnippetCommand : ValidationError
}

class ValidationException(val error: ValidationError) : IllegalArgumentException(error.toString())
