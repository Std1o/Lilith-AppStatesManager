package com.stdio.lilith_lint

import com.android.tools.lint.client.api.IssueRegistry
import com.android.tools.lint.detector.api.Issue
import com.example.lint.MissingProtectDetector

class LilithIssueRegistry : IssueRegistry() {
    override val issues: List<Issue> = listOf(MissingProtectDetector.ISSUE)
}