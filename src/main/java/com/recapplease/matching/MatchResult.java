package com.recapplease.matching;

import java.util.List;

public record MatchResult(List<PhotoMatch> photos, List<Concert> concerts) {
}
