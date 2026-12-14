#!/usr/bin/env bash

# Тесты API ru.otus.module4.phoneBook
# Проверяются: POST /, GET /phone, GET /phone/{phone},
# PUT /phone/{id}, DELETE /phone/{id} + негативные сценарии.

set -u

BASE_URL="${BASE_URL:-http://localhost:8080}"
PHONE_NUMBERS="7$(date +%s)"  # генерируем "случайный" номер
PREF="+"
ENC_PREF="%2B"  # для URL нужно кодировать символы (не цифры)
PHONE="${PREF}${PHONE_NUMBERS}"
ENCODED_PHONE="${ENC_PREF}${PHONE_NUMBERS}"
ID=""

passed=0
failed=0

# ─── Предупреждение перед запуском ───────────────────────
ANSWER='Y'
#printf 'Тестируем на рабочей базе (%s) (Y/N)? ' "$BASE_URL"
#read -r ANSWER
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
# print_result "название теста" "ожидаемый код" "фактический код" [тело]
print_result() {
  local name="$1" expected="$2" actual="$3" body="${4:-}"
  if [ "$expected" = "$actual" ]; then
    passed=$((passed + 1))
    echo "PASS  [$expected] $name"
    [ -n "$body" ] && echo "      body: $body"
  else
    failed=$((failed + 1))
    echo "FAIL  [$expected expected, got $actual] $name"
    [ -n "$body" ] && echo "      body: $body"
  fi
}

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
post_status() {
  curl -s -o /dev/null -w "%{http_code}" -X POST "$BASE_URL/" \
    -H "Content-Type: application/json" -d "$1"
}

section() {
  echo
  echo "===== $1 ====="
}

# ---------- 0. Проверка доступности сервера ----------
section "0. Сервер доступен?"
PING=$(curl -s -o /dev/null -w "%{http_code}" "$BASE_URL/phone")
if [ "$PING" = "000" ]; then
  echo "Сервер на $BASE_URL не отвечает. Запусти приложение и повтори."
  exit 1
fi
echo "Сервер отвечает (статус $PING)."

# ---------- 1. Позитивные сценарии ----------

section "1. POST / — создание записи (ожидаем 201)"
CREATE_BODY='{"phone":"'"$PHONE"'","fio":"Иванов Иван Иванович","zipCode":"603000","address":"ул. Большая Покровская, 1"}'
echo ">>> создаём запись:"
echo "$CREATE_BODY" | jq .
RESP=$(curl -s -w "\n%{http_code}" -X POST "$BASE_URL/" -H "Content-Type: application/json" -d "$CREATE_BODY")
STATUS=$(echo "$RESP" | tail -n 1)
BODY=$(echo "$RESP" | sed '$d')
echo ">>> сервер ответил (код $STATUS):"
echo "$BODY" | jq .
check "создание записи" "201" "$STATUS" "$BODY"


section "2. GET /phone — список всех (ожидаем 200 и запись в списке)"
REQUEST_URL="$BASE_URL/phone"
printf '>>> curl -s -w "\\n%%{http_code}" "%s"\n' "$REQUEST_URL"
RESP=$(curl -s -w "\n%{http_code}" "$REQUEST_URL")
STATUS=$(echo "$RESP" | tail -n 1)
BODY=$(echo "$RESP" | sed '$d')
echo ">>> ответ (код $STATUS), всего записей: $(echo "$BODY" | jq length)"
echo "$BODY" | jq .
check "список всех записей" "200" "$STATUS" "$BODY"
if echo "$BODY" | jq -e --arg p "$PHONE" '.[] | select(.phone == $p)' > /dev/null; then
  passed=$((passed + 1)); echo "PASS  созданная запись есть в списке"
else
  failed=$((failed + 1)); echo "FAIL  созданная запись НЕ найдена в списке"
fi

section "3. GET /phone/{phone} — поиск по телефону (ожидаем 200 и данные записи)"
REQUEST_URL="$BASE_URL/phone/$ENCODED_PHONE"
printf '>>> curl -s -w "\\n%%{http_code}" "%s"\n' "$REQUEST_URL"
RESP=$(curl -s -w "\n%{http_code}" "$REQUEST_URL")
STATUS=$(echo "$RESP" | tail -n 1)
BODY=$(echo "$RESP" | sed '$d')
echo ">>> ответ (код $STATUS):"
echo "$BODY" | jq .
check "поиск по телефону" "200" "$STATUS" "$BODY"
if echo "$BODY" | grep -q "Иванов"; then
  passed=$((passed + 1)); echo "PASS  в записи найден fio=Иванов..."
else
  failed=$((failed + 1)); echo "FAIL  fio=Иванов... в записи не найден"
fi

if [ -n "$ID" ]; then
  section "4. PUT /phone/{id} — обновление (ожидаем 200)"
  STATUS=$(curl -s -o /dev/null -w "%{http_code}" -X PUT "$BASE_URL/phone/$ID" \
    -H "Content-Type: application/json" \
    -d '{"phone":"'"$ENCODED_PHONE"'","fio":"Петров Пётр Петрович","zipCode":"603155","address":"ул. Рождественская, 12"}')
  check "обновление записи" "200" "$STATUS"

  section "5. GET /phone/{phone} — проверка обновления (ожидаем Петров и новый адрес)"
  BODY=$(curl -s "$BASE_URL/phone/$ENCODED_PHONE")
  if echo "$BODY" | grep -q "Петров"; then
    passed=$((passed + 1)); echo "PASS  fio обновлён на Петров..."
  else
    failed=$((failed + 1)); echo "FAIL  fio НЕ обновлён: $BODY"
  fi
  if echo "$BODY" | grep -q "Рождественская"; then
    passed=$((passed + 1)); echo "PASS  адрес обновлён"
  else
    failed=$((failed + 1)); echo "FAIL  адрес НЕ обновлён: $BODY"
  fi
fi

# ---------- 2. Негативные сценарии ----------

section "6. GET /phone/{phone} — несуществующий телефон (ожидаем 404)"
STATUS=$(curl -s -o /dev/null -w "%{http_code}" "$BASE_URL/phone/%2B79990000000")
check "поиск несуществующего" "404" "$STATUS"

section "7. PUT /phone/{id} — несуществующий id (ожидаем 404)"
STATUS=$(curl -s -o /dev/null -w "%{http_code}" -X PUT "$BASE_URL/phone/00000000-0000-0000-0000-000000000000" \
  -H "Content-Type: application/json" \
  -d '{"phone":"'"$ENCODED_PHONE"'","fio":"X","zipCode":"1","address":"Y"}')
check "обновление несуществующего" "404" "$STATUS"

section "8. DELETE /phone/{id} — несуществующий id (ожидаем 404)"
STATUS=$(curl -s -o /dev/null -w "%{http_code}" -X DELETE "$BASE_URL/phone/00000000-0000-0000-0000-000000000000")
check "удаление несуществующего" "404" "$STATUS"

section "9. POST / — битый JSON (ожидаем 400)"
STATUS=$(post_status '{"phone": }')
check "битый JSON" "400" "$STATUS"

section "10. POST / — пустое тело (ожидаем 400)"
STATUS=$(post_status '')
check "пустое тело" "400" "$STATUS"

section "11. POST / — без обязательных полей (ожидаем 400)"
STATUS=$(post_status '{"phone":"'"$ENCODED_PHONE"'"}')
check "нет поля fio" "400" "$STATUS"

# ---------- 3. Очистка ----------

if [ -n "$ID" ]; then
  section "12. DELETE /phone/{id} — удаление (ожидаем 200)"
  STATUS=$(curl -s -o /dev/null -w "%{http_code}" -X DELETE "$BASE_URL/phone/$ID")
  check "удаление записи" "200" "$STATUS"

  section "13. GET /phone/{phone} — удалённая запись (ожидаем 404)"
  STATUS=$(curl -s -o /dev/null -w "%{http_code}" "$BASE_URL/phone/$ENCODED_PHONE")
  check "запись после удаления" "404" "$STATUS"
fi

# ---------- Итоги ----------

echo
echo "==============================="
echo "ИТОГО: PASS=$passed FAIL=$failed"
echo "==============================="
[ "$failed" -eq 0 ] && echo "Все тесты прошли." || echo "Есть упавшие тесты — смотри FAIL выше."
exit "$failed"
