// Package openai extends CLIProxyAPI's local model catalog with explicit search modes.
package openai

import (
	"encoding/json"
	"fmt"
	"github.com/gin-gonic/gin"
	"github.com/router-for-me/CLIProxyAPI/v8/internal/registry"
	"github.com/router-for-me/CLIProxyAPI/v8/sdk/api/handlers"
	"strings"
)

func sunnyBlocked(id string) bool {
	id = strings.ToLower(strings.TrimSpace(id))
	id = strings.TrimPrefix(id, "models/")
	if strings.HasPrefix(id, "ais-") {
		// Reserve AIS IDs for registered Gemini API key routes, including generated suffixes.
		base := strings.TrimSuffix(strings.TrimSuffix(id, "-web"), "-plain")
		if pos := strings.LastIndexByte(base, '-'); pos > 0 {
			switch base[pos+1:] {
			case "minimal", "low", "medium", "high", "xhigh", "max", "none", "auto":
				base = base[:pos]
			}
		}
		providers := registry.GetGlobalRegistry().GetModelProviders(base)
		if len(providers) != 1 || providers[0] != "gemini" {
			return true
		}
	}
	for _, prefix := range []string{"ais-", "pg-"} {
		id = strings.TrimPrefix(id, prefix)
	}
	for _, name := range []string{"gemini-4-argon", "4a"} {
		if id == name || strings.HasPrefix(id, name+"-") || strings.HasPrefix(id, name+"(") {
			return true
		}
	}
	return false
}

func sunnyProvider(id string) string {
	providers := registry.GetGlobalRegistry().GetModelProviders(id)
	if len(providers) > 0 {
		if strings.HasPrefix(id, "ais-gemini-") {
			return "ais"
		}
		raw := strings.TrimPrefix(id, "pg-")
		short, _, _ := strings.Cut(raw, "-")
		if strings.HasPrefix(raw, "gemini-") || short == "4n" || short == "4h" || short == "4c" {
			return "google"
		}
	}
	if len(providers) != 1 {
		return ""
	}
	switch providers[0] {
	case "codex":
		if strings.HasPrefix(id, "gpt-") || strings.HasPrefix(id, "codex-") {
			return "codex"
		}
	}
	return ""
}

func sunnyFamily(id, family string) bool {
	return id == family || strings.HasPrefix(id, family+"-") || (family == "gemini-4" && strings.HasPrefix(id, family+"."))
}

func sunnyLevels(id, provider string) []string {
	if !((provider == "ais" && sunnyFamily(strings.TrimPrefix(id, "ais-"), "gemini-4")) ||
		(provider == "codex" && sunnyFamily(id, "gpt-6.3"))) {
		return nil
	}
	if provider == "ais" {
		provider = "gemini"
	}
	info := registry.LookupModelInfo(id, provider)
	if info == nil || info.Thinking == nil {
		return nil
	}
	return info.Thinking.Levels
}

func sunnyModels(models []map[string]any) []map[string]any {
	result := make([]map[string]any, 0, len(models))
	exists := map[string]bool{}
	for _, m := range models {
		if id, ok := m["id"].(string); ok && !sunnyBlocked(id) {
			result = append(result, m)
			exists[id] = true
		}
	}
	for _, m := range models {
		id, _ := m["id"].(string)
		if !exists[id] {
			continue
		}
		provider := sunnyProvider(id)
		if provider == "" {
			continue
		}
		suffixes := []string{"-web", "-plain"}
		for _, level := range sunnyLevels(id, provider) {
			suffixes = append(suffixes, "-"+level, "-"+level+"-web", "-"+level+"-plain")
		}
		for _, suffix := range suffixes {
			if exists[id+suffix] {
				continue
			}
			copy := map[string]any{}
			for k, v := range m {
				copy[k] = v
			}
			copy["id"] = id + suffix
			exists[id+suffix] = true
			result = append(result, copy)
		}
	}
	return result
}

func sunnyRead(c *gin.Context) ([]byte, error) {
	raw, err := handlers.ReadRequestBody(c)
	if err != nil {
		return nil, err
	}
	var request struct{ Model string }
	if json.Unmarshal(raw, &request) != nil {
		return raw, nil
	}
	id := request.Model
	if sunnyBlocked(id) {
		return nil, fmt.Errorf("model is disabled")
	}
	web := strings.HasSuffix(id, "-web")
	mode := web || strings.HasSuffix(id, "-plain")
	if len(registry.GetGlobalRegistry().GetModelProviders(id)) > 0 {
		return raw, nil
	}
	base := id
	if mode {
		base = id[:strings.LastIndexByte(id, '-')]
	}
	provider := sunnyProvider(base)
	effort := ""
	if provider == "" {
		if pos := strings.LastIndexByte(base, '-'); pos > 0 {
			candidate := base[:pos]
			p := sunnyProvider(candidate)
			for _, level := range sunnyLevels(candidate, p) {
				if level == base[pos+1:] {
					base, provider, effort = candidate, p, level
					break
				}
			}
		}
	}
	if !mode && effort == "" {
		return raw, nil
	}
	if provider == "" {
		return nil, fmt.Errorf("this model does not support Sunny search modes")
	}
	var obj map[string]json.RawMessage
	if err = json.Unmarshal(raw, &obj); err != nil {
		return nil, err
	}
	obj["model"], _ = json.Marshal(base)
	if effort != "" {
		obj["reasoning_effort"], _ = json.Marshal(effort)
		if _, ok := obj["input"]; ok {
			var reasoning map[string]json.RawMessage
			_ = json.Unmarshal(obj["reasoning"], &reasoning)
			if reasoning == nil {
				reasoning = map[string]json.RawMessage{}
			}
			reasoning["effort"] = obj["reasoning_effort"]
			obj["reasoning"], _ = json.Marshal(reasoning)
		}
	}
	if !mode {
		return json.Marshal(obj)
	}
	for _, field := range []string{"web_search_options", "googleSearch", "google_search"} {
		delete(obj, field)
	}
	var tools []map[string]json.RawMessage
	if _, ok := obj["tools"]; ok {
		if err = json.Unmarshal(obj["tools"], &tools); err != nil {
			return nil, fmt.Errorf("invalid tools")
		}
	}
	filter := tools[:0]
	for _, tool := range tools {
		var name string
		_ = json.Unmarshal(tool["type"], &name)
		if strings.HasPrefix(name, "web_search") || name == "google_search" || tool["googleSearch"] != nil || tool["google_search"] != nil {
			continue
		}
		filter = append(filter, tool)
	}
	if web {
		if provider == "google" {
			obj["web_search_options"] = json.RawMessage("{}")
		} else if provider == "ais" && strings.HasSuffix(c.Request.URL.Path, "/chat/completions") {
			filter = append(filter, map[string]json.RawMessage{"google_search": json.RawMessage("{}")})
		} else {
			typ, _ := json.Marshal("web_search")
			filter = append(filter, map[string]json.RawMessage{"type": typ})
		}
	} else if provider == "codex" {
		var items []map[string]json.RawMessage
		if json.Unmarshal(obj["input"], &items) == nil {
			for _, item := range items {
				var t string
				_ = json.Unmarshal(item["type"], &t)
				if t == "web_search_call" {
					return nil, fmt.Errorf("remove search history to use -plain")
				}
			}
		}
	}
	if len(filter) > 0 {
		obj["tools"], _ = json.Marshal(filter)
	} else {
		delete(obj, "tools")
	}
	var choice struct{ Type string }
	_ = json.Unmarshal(obj["tool_choice"], &choice)
	if strings.HasPrefix(choice.Type, "web_search") || choice.Type == "google_search" || len(filter) == 0 || web && string(obj["tool_choice"]) == "\"none\"" {
		delete(obj, "tool_choice")
	}
	return json.Marshal(obj)
}
