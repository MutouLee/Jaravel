@extends('layouts.app')

@section('title', '编辑待办')

@section('content')
  <h1>编辑待办</h1>

  <form class="add" method="post" action="/todos/{{ $todo->id }}">
    @csrf
    @method('PUT')
    <input type="text" name="title" maxlength="100"
           value="{{ old('title', $todo->title) }}" autofocus>
    <button type="submit">保存</button>
    <a href="/">取消</a>
  </form>
  @error('title')
    <p class="error">{{ $message }}</p>
  @enderror
@endsection
