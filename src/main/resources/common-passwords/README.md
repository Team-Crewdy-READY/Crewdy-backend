# 흔한 비밀번호 목록

가입과 비밀번호 재설정에서 거절하는 비밀번호다 (D-097). 공개 자료 [SecLists](https://github.com/danielmiessler/SecLists)의 `Passwords/Common-Credentials/100k-most-used-passwords-NCSC.txt`(커밋 462eefc)에서 골랐다. 라이선스는 MIT이고 글은 [LICENSE](LICENSE)에 있다.

- 10~64자만 남겼다. 나머지는 길이에서 먼저 거절된다.
- 소문자로 바꿔 겹치는 것을 뺐다. 서버도 소문자로 바꿔 견준다.
- 이메일처럼 생긴 것은 뺐다.
