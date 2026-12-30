package com.twofold.app.data.backup

import java.lang.reflect.Constructor
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Modifier

/**
 * Turns a backup record into a local entity (and back) by matching column names to the entity's fields, so a new column
 * is covered automatically and a table cannot be forgotten. The entities are plain data classes whose constructor
 * parameters are their fields in declaration order; the unit tests round-trip every entity to prove it.
 */
internal object EntityCodec {

    private fun fieldsOf(entity: Class<*>) =
        entity.declaredFields.filter { !Modifier.isStatic(it.modifiers) && !it.isSynthetic }

    private fun constructorOf(entity: Class<*>, parameters: Int): Constructor<*> =
        entity.declaredConstructors.firstOrNull { !it.isSynthetic && it.parameterCount == parameters }
            ?: throw BackupException.Malformed("cannot build ${entity.simpleName}")

    /** The record for [entity], as the columns an export would write (everything except the local `pendingSync` flag). */
    fun toRow(entity: Any): BackupRow {
        val row = LinkedHashMap<String, Any?>()
        for (field in fieldsOf(entity.javaClass)) {
            if (field.name == PENDING_SYNC) continue
            field.isAccessible = true
            // Whole numbers are always Long in a backup row, whatever width the entity field has.
            row[field.name] = field.get(entity).let { if (it is Int) it.toLong() else it }
        }
        return row
    }

    /** Builds an entity from [row]. Throws [BackupException.Malformed] naming the field when a value is missing or wrong. */
    fun build(entity: Class<*>, row: BackupRow): Any {
        val fields = fieldsOf(entity)
        val constructor = constructorOf(entity, fields.size)
        val args = fields.mapIndexed { index, field ->
            convert(entity.simpleName, field.name, constructor.parameterTypes[index], row)
        }
        return try {
            constructor.newInstance(*args.toTypedArray())
        } catch (e: InvocationTargetException) {
            throw BackupException.Malformed("${entity.simpleName} has an empty value where one is required")
        }
    }

    private fun convert(owner: String, name: String, type: Class<*>, row: BackupRow): Any? {
        if (name == PENDING_SYNC) return false
        val present = row.containsKey(name)
        val value = row[name]
        fun bad(): Nothing = throw BackupException.Malformed("\"$name\" in $owner has the wrong kind of value")
        return when (type) {
            String::class.java -> when {
                value == null -> if (present) null else throw BackupException.Malformed("\"$name\" is missing in $owner")
                value is String -> value
                else -> bad()
            }
            Long::class.javaPrimitiveType, Long::class.javaObjectType ->
                toLong(value, nullable = type == Long::class.javaObjectType, missing = !present, name, owner)
            Int::class.javaPrimitiveType, Int::class.javaObjectType -> {
                val long = toLong(value, nullable = type == Int::class.javaObjectType, missing = !present, name, owner)
                if (long == null) null else if (long in Int.MIN_VALUE..Int.MAX_VALUE) long.toInt() else bad()
            }
            Boolean::class.javaPrimitiveType, Boolean::class.javaObjectType -> when (value) {
                is Boolean -> value
                is Long -> value != 0L
                else -> bad()
            }
            else -> throw BackupException.Malformed("\"$name\" in $owner has a type that cannot be restored")
        }
    }

    private fun toLong(value: Any?, nullable: Boolean, missing: Boolean, name: String, owner: String): Long? = when {
        value == null -> if (nullable) null else throw BackupException.Malformed("\"$name\" is ${if (missing) "missing" else "empty"} in $owner")
        value is Long -> value
        value is Double && value == Math.rint(value) && !value.isInfinite() -> value.toLong()
        else -> throw BackupException.Malformed("\"$name\" in $owner is not a whole number")
    }

    private const val PENDING_SYNC = "pendingSync"
}
