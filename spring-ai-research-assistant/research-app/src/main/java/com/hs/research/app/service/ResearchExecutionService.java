package com.hs.research.app.service;

import com.hs.research.common.dto.ResearchResponse;
import com.hs.research.common.dto.ResearchRunOptions;

public interface ResearchExecutionService {

	ResearchResponse execute(ResearchRunOptions options);
}