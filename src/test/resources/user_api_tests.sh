#!/usr/bin/env bash

# Тесты API ru.otus.module4.homework.api.UserAPI
# Проверяются: POST /user, GET /user, GET /user/find, GET /user/{id},
# PUT /user/{id}, POST /user/{id}/role, GET /user/role/{code},
# DELETE /user/{id} + негативные сценарии.

set -u

BASE_URL="${BASE_URL:-http://localhost:8080}"
STAMP=$(date +%s)
LAST_NAME="Иванов$STAMP"     # уникальная фамилия, чтобы не мешать чужим данным
ID=""

passed=0
failed=0

# ─── Предупреждение перед запуском ───────────────────────
ANSWER='Y'
case "$ANSWER" in
  [yY]|[yY][eE][sS])
    echo ">>> Подтверждено: тестируем $BASE_URL"
    ;;
  *)
    echo ">>> Отмена."
    exit 1
    ;;
esac

# ---------- служебные функции ----------
# check "название" "ожидаемый код" "фактический код" "тело"
check() {
  local name="$1" expected="$2" actual="$3" body="${4:-}"
  if [ "$expected" = "$actual" ]; then
    passed=$((passed + 1))
    echo "PASS  [$expected] $name"
    [ -n "$body" ] && echo "      body: $(echo "$body" | head -c 200)"
  else
    failed=$((failed + 1))
    echo "FAIL  [expected $expected, got $actual] $name"
    [ -n "$body" ] && echo "      body: $(echo "$body" | head -c 200)"
  fi
}

# POST-запрос, вывод: код статуса
post_status() { # post_status url body
  curl -s -o /dev/null -w "%{http_code}" -X POST "$1" \
    -H "Content-Type: application/json" -d "$2"
}

section() {
  echo
  echo "===== $1 ====="
}

# ---------- 0. Проверка доступности сервера ----------
section "0. Сервер доступен?"
PING=$(curl -s -o /dev/null -w "%{http_code}" "$BASE_URL/user")
if [ "$PING" = "000" ]; then
  echo "Сервер на $BASE_URL не отвечает. Запусти приложение и повтори."
  exit 1
fi
echo "Сервер отвечает (статус $PING)."

# ---------- 1. Позитивные сценарии ----------

section "1. POST /user — создание пользователя (ожидаем 201)"
CREATE_BODY='{"firstName":"Иван","lastName":"'"$LAST_NAME"'","age":30}'
echo ">>> создаём пользователя:"
echo "$CREATE_BODY" | jq .
RESP=$(curl -s -w "\n%{http_code}" -X POST "$BASE_URL/user" \
  -H "Content-Type: application/json" -d "$CREATE_BODY")
STATUS=$(echo "$RESP" | tail -n 1)
BODY=$(echo "$RESP" | sed '$d')
echo ">>> сервер ответил (код $STATUS):"
echo "$BODY" | jq .
check "создание пользователя" "201" "$STATUS" "$BODY"

ID=$(echo "$BODY" | sed -n 's/.*"id":"\([0-9a-f-]*\)".*/\1/p')
if [ -z "$ID" ]; then
  echo "FAIL  не удалось извлечь id из ответа — дальше тесты на /{id} пропущены"
  failed=$((failed + 1))
else
  echo ">>> id = $ID"
fi

section "2. GET /user — список всех (ожидаем 200 и запись в списке)"
REQUEST_URL="$BASE_URL/user"
printf '>>> curl -s -w "\\n%%{http_code}" "%s"\n' "$REQUEST_URL"
RESP=$(curl -s -w "\n%{http_code}" "$REQUEST_URL")
STATUS=$(echo "$RESP" | tail -n 1)
BODY=$(echo "$RESP" | sed '$d')
echo ">>> ответ (код $STATUS), всего пользователей: $(echo "$BODY" | jq length 2>/dev/null)"
check "список всех пользователей" "200" "$STATUS" "$BODY"
if [ -n "$ID" ] && echo "$BODY" | grep -q "$ID"; then
  passed=$((passed + 1)); echo "PASS  созданный пользователь есть в списке"
else
  failed=$((failed + 1)); echo "FAIL  созданный пользователь НЕ найден в списке"
fi

if [ -n "$ID" ]; then
  section "3. GET /user/{id} — один пользователь (ожидаем 200)"
  REQUEST_URL="$BASE_URL/user/$ID"
  printf '>>> curl -s -w "\\n%%{http_code}" "%s"\n' "$REQUEST_URL"
  RESP=$(curl -s -w "\n%{http_code}" "$REQUEST_URL")
  STATUS=$(echo "$RESP" | tail -n 1)
  BODY=$(echo "$RESP" | sed '$d')
  echo ">>> ответ (код $STATUS):"
  echo "$BODY" | jq .
  check "получение пользователя по id" "200" "$STATUS" "$BODY"
  if echo "$BODY" | grep -q "$LAST_NAME"; then
    passed=$((passed + 1)); echo "PASS  в ответе найден lastName=$LAST_NAME"
  else
    failed=$((failed + 1)); echo "FAIL  lastName=$LAST_NAME не найден: $BODY"
  fi
fi

section "4. GET /user/find?lastName=... — поиск по фамилии (ожидаем 200)"
printf '>>> curl -s -G --data-urlencode "lastName=%s" "%s/user/find"\n' "$LAST_NAME" "$BASE_URL"
RESP=$(curl -s -G --data-urlencode "lastName=$LAST_NAME" -w "\n%{http_code}" "$BASE_URL/user/find")
STATUS=$(echo "$RESP" | tail -n 1)
BODY=$(echo "$RESP" | sed '$d')
echo ">>> ответ (код $STATUS):"
echo "$BODY" | jq .
check "поиск по фамилии" "200" "$STATUS" "$BODY"
if [ -n "$ID" ] && echo "$BODY" | grep -q "$ID"; then
  passed=$((passed + 1)); echo "PASS  пользователь найден по фамилии"
else
  failed=$((failed + 1)); echo "FAIL  пользователь по фамилии НЕ найден"
fi

if [ -n "$ID" ]; then
  section "5. PUT /user/{id} — обновление (ожидаем 200)"
  REQUEST_URL="$BASE_URL/user/$ID"
  UPDATE_BODY='{"firstName":"Иван","lastName":"'"$LAST_NAME"'","age":31}'
  STATUS=$(curl -s -o /dev/null -w "%{http_code}" -X PUT "$REQUEST_URL" \
    -H "Content-Type: application/json" -d "$UPDATE_BODY")
  check "обновление пользователя" "200" "$STATUS"

  section "6. GET /user/{id} — проверка обновления (ожидаем age=31)"
  BODY=$(curl -s "$BASE_URL/user/$ID")
  if echo "$BODY" | grep -q '"age":31'; then
    passed=$((passed + 1)); echo "PASS  age обновлён на 31"
  else
    failed=$((failed + 1)); echo "FAIL  age НЕ обновлён: $BODY"
  fi
fi

section "7. POST /user/{id}/role — назначение роли (ожидаем 200)"
if [ -n "$ID" ]; then
  STATUS=$(post_status "$BASE_URL/user/$ID/role" '{"roleCode":"User"}')
  check "назначение роли" "200" "$STATUS"
  if [ "$STATUS" = "400" ]; then
    echo ">>> подсказка: кода роли User нет в справочнике roles — добавь её миграцией"
    echo ">>> или подставь существующий код (см. SELECT code FROM roles)"
  fi
else
  echo "SKIP: id не получен на шаге 1"
fi

section "8. GET /user/role/{code} — пользователи с ролью (ожидаем 200)"
RESP=$(curl -s -w "\n%{http_code}" "$BASE_URL/user/role/User")
STATUS=$(echo "$RESP" | tail -n 1)
BODY=$(echo "$RESP" | sed '$d')
check "выборка по роли" "200" "$STATUS" "$BODY"
if [ "$STATUS" = "200" ] && [ -n "$ID" ] && echo "$BODY" | grep -q "$ID"; then
  passed=$((passed + 1)); echo "PASS  пользователь в списке по роли"
else
  failed=$((failed + 1)); echo "FAIL  пользователь НЕ найден в списке по роли (или роль не назначена)"
fi

# ---------- 2. Негативные сценарии ----------

section "9. GET /user/{id} — несуществующий id (ожидаем 404)"
STATUS=$(curl -s -o /dev/null -w "%{http_code}" \
  "$BASE_URL/user/00000000-0000-0000-0000-000000000000")
check "несуществующий id" "404" "$STATUS"

section "10. PUT /user/{id} — несуществующий id (ожидаем 404)"
STATUS=$(curl -s -o /dev/null -w "%{http_code}" -X PUT \
  "$BASE_URL/user/00000000-0000-0000-0000-000000000000" \
  -H "Content-Type: application/json" \
  -d '{"firstName":"X","lastName":"Y","age":1}')
check "обновление несуществующего" "404" "$STATUS"

section "11. DELETE /user/{id} — несуществующий id (ожидаем 404)"
STATUS=$(curl -s -o /dev/null -w "%{http_code}" -X DELETE \
  "$BASE_URL/user/00000000-0000-0000-0000-000000000000")
check "удаление несуществующего" "404" "$STATUS"

section "12. POST /user — битый JSON (ожидаем 400)"
STATUS=$(post_status "$BASE_URL/user" '{"firstName": }')
check "битый JSON" "400" "$STATUS"

section "13. POST /user — пустое тело (ожидаем 400)"
STATUS=$(post_status "$BASE_URL/user" '')
check "пустое тело" "400" "$STATUS"

section "14. POST /user — без обязательных полей (ожидаем 400)"
STATUS=$(post_status "$BASE_URL/user" '{"firstName":"Иван"}')
check "нет lastName и age" "400" "$STATUS"

section "15. GET /user/find — без параметра lastName (ожидаем 400)"
STATUS=$(curl -s -o /dev/null -w "%{http_code}" "$BASE_URL/user/find")
check "нет обязательного query-параметра" "400" "$STATUS"

section "16. POST /user/{id}/role — несуществующий код роли (ожидаем 400)"
if [ -n "$ID" ]; then
  STATUS=$(post_status "$BASE_URL/user/$ID/role" '{"roleCode":"NO_SUCH_ROLE"}')
  check "несуществующая роль" "400" "$STATUS"
else
  echo "SKIP: id не получен на шаге 1"
fi

# ---------- 3. Очистка ----------

if [ -n "$ID" ]; then
  section "17. DELETE /user/{id} — удаление (ожидаем 200)"
  STATUS=$(curl -s -o /dev/null -w "%{http_code}" -X DELETE "$BASE_URL/user/$ID")
  check "удаление пользователя" "200" "$STATUS"

  section "18. GET /user/{id} — удалённый пользователь (ожидаем 404)"
  STATUS=$(curl -s -o /dev/null -w "%{http_code}" "$BASE_URL/user/$ID")
  check "пользователь после удаления" "404" "$STATUS"

  section "19. GET /user/find — удалённый в поиске (ожидаем пустой список)"
  BODY=$(curl -s -G --data-urlencode "lastName=$LAST_NAME" "$BASE_URL/user/find")
  if echo "$BODY" | grep -q "$ID"; then
    failed=$((failed + 1)); echo "FAIL  удалённый пользователь найден в поиске: $BODY"
  else
    passed=$((passed + 1)); echo "PASS  удалённый пользователь в поиске отсутствует"
  fi

fi

# ---------- Итоги ----------

echo
echo "==============================="
echo "ИТОГО: PASS=$passed FAIL=$failed"
echo "==============================="
[ "$failed" -eq 0 ] && echo "Все тесты прошли." || echo "Есть упавшие тесты — смотри FAIL выше."
exit "$failed"
