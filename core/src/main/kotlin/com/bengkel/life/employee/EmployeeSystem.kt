package com.bengkel.life.employee

enum class EmployeeSpecialty(val displayName: String) {
    UMUM("Mekanik Umum"),
    MESIN("Spesialis Mesin"),
    KELISTRIKAN("Spesialis Kelistrikan & Aki"),
    BODY_CAT("Spesialis Bodi & Cat")
}

data class MechanicEmployee(
    val id: String,
    val name: String,
    val specialty: EmployeeSpecialty,
    var skillLevel: Int,
    val dailySalary: Int,
    var assignedToServiceBay: Boolean = true,
    var hired: Boolean = false
) {
    val workSpeedContribution: Float
        get() = if (!hired || !assignedToServiceBay) 0f else 0.35f + (skillLevel - 1) * 0.15f

    val trainingCost: Int
        get() = skillLevel * 750
}

class EmployeeSystem {
    private val roster = mutableListOf(
        MechanicEmployee(
            id = "emp_dito",
            name = "Dito",
            specialty = EmployeeSpecialty.UMUM,
            skillLevel = 1,
            dailySalary = 300
        ),
        MechanicEmployee(
            id = "emp_bayu",
            name = "Bayu",
            specialty = EmployeeSpecialty.MESIN,
            skillLevel = 2,
            dailySalary = 450
        ),
        MechanicEmployee(
            id = "emp_agus",
            name = "Agus",
            specialty = EmployeeSpecialty.BODY_CAT,
            skillLevel = 2,
            dailySalary = 475
        ),
        MechanicEmployee(
            id = "emp_sinta",
            name = "Sinta",
            specialty = EmployeeSpecialty.KELISTRIKAN,
            skillLevel = 3,
            dailySalary = 550
        ),
        MechanicEmployee(
            id = "emp_joko",
            name = "Joko",
            specialty = EmployeeSpecialty.UMUM,
            skillLevel = 1,
            dailySalary = 250
        )
    )

    fun getAllCandidates(): List<MechanicEmployee> = roster.toList()

    fun getHiredEmployees(): List<MechanicEmployee> = roster.filter { it.hired }

    fun getTotalDailySalaries(): Int = getHiredEmployees().sumOf { it.dailySalary }

    fun getTotalEmployeeWorkSpeed(): Float = getHiredEmployees().sumOf { it.workSpeedContribution.toDouble() }.toFloat()

    fun hireEmployee(id: String, maxEmployees: Int): MechanicEmployee? {
        if (getHiredEmployees().size >= maxEmployees) return null
        val candidate = roster.find { it.id == id && !it.hired } ?: return null
        candidate.hired = true
        candidate.assignedToServiceBay = true
        return candidate
    }

    fun toggleAssignment(id: String): MechanicEmployee? {
        val emp = roster.find { it.id == id && it.hired } ?: return null
        emp.assignedToServiceBay = !emp.assignedToServiceBay
        return emp
    }

    fun trainEmployee(id: String): MechanicEmployee? {
        val emp = roster.find { it.id == id && it.hired } ?: return null
        if (emp.skillLevel >= 5) return null
        emp.skillLevel += 1
        return emp
    }

        fun restoreHiredState(entries: List<Triple<String, Int, Boolean>>) {
        val baseSkills = mapOf(
            "emp_dito" to 1, "emp_bayu" to 2, "emp_agus" to 2,
            "emp_sinta" to 3, "emp_joko" to 1
        )
        roster.forEach {
            it.hired = false
            it.skillLevel = baseSkills[it.id] ?: 1
            it.assignedToServiceBay = true
        }
        entries.forEach { (id, skill, assigned) ->
            val emp = roster.find { it.id == id } ?: return@forEach
            emp.hired = true
            emp.skillLevel = skill.coerceIn(1, 5)
            emp.assignedToServiceBay = assigned
        }
        }
        
}
