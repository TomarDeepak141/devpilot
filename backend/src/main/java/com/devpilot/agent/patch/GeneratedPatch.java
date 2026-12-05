package com.devpilot.agent.patch;

import java.util.List;

public record GeneratedPatch(String summary, List<PatchFile> files, List<String> notes) {}
